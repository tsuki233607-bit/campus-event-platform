package com.campus.event.service;

import com.campus.event.common.ApiException;
import com.campus.event.common.Paging;
import com.campus.event.domain.Activity;
import com.campus.event.domain.Enums.ParticipationStatus;
import com.campus.event.domain.Participation;
import com.campus.event.dto.Views;
import com.campus.event.repository.ActivityRepository;
import com.campus.event.repository.NotificationRepository;
import com.campus.event.repository.ParticipationRepository;
import com.campus.event.security.UserPrincipal;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * In-app notification centre. Event notifications (review result, waitlist
 * promotion/skip) are written inside the caller's existing transaction; the
 * scheduled reminder scan has its own transaction and a unique dedupe key.
 */
@Service
public class NotificationService {

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);
    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("MM月dd日 HH:mm");
    private static final int MAX_BODY = 500;

    private final NotificationRepository notificationRepository;
    private final ActivityRepository activityRepository;
    private final ParticipationRepository participationRepository;
    private final Clock clock;
    private final boolean remindersEnabled;
    private final long windowHours;

    public NotificationService(NotificationRepository notificationRepository,
                               ActivityRepository activityRepository,
                               ParticipationRepository participationRepository,
                               Clock clock,
                               @Value("${app.reminders.enabled:true}") boolean remindersEnabled,
                               @Value("${app.reminders.window-hours:24}") long windowHours) {
        this.notificationRepository = notificationRepository;
        this.activityRepository = activityRepository;
        this.participationRepository = participationRepository;
        this.clock = clock;
        this.remindersEnabled = remindersEnabled;
        this.windowHours = windowHours;
    }

    public void notifyActivityApproved(Activity activity, LocalDateTime now) {
        notificationRepository.insert(activity.organizerId(), "ACTIVITY_APPROVED", "活动审核通过",
                "你提交的《" + activity.title() + "》已通过审核并发布，学生现在可以看到并报名。",
                activity.id(), null, now);
    }

    public void notifyActivityRejected(Activity activity, String reason, LocalDateTime now) {
        notificationRepository.insert(activity.organizerId(), "ACTIVITY_REJECTED", "活动审核未通过",
                clip("你提交的《" + activity.title() + "》被驳回：" + reason + "。请修改后重新提交审核。"),
                activity.id(), null, now);
    }

    public void notifyWaitlistPromoted(long userId, Activity activity, Long ticket, LocalDateTime now) {
        notificationRepository.insert(userId, "WAITLIST_PROMOTED", "候补递补成功",
                clip("你在《" + activity.title() + "》的候补" + (ticket == null ? "" : "（排队号 " + ticket + "）")
                        + "已递补成功，请于 " + TIME_FORMAT.format(activity.startAt()) + " 到 "
                        + activity.location() + " 参加活动。"),
                activity.id(), null, now);
    }

    public void notifyWaitlistSkipped(long userId, Activity activity, Long ticket, List<String> details,
                                      LocalDateTime now) {
        String detailText = details == null || details.isEmpty() ? "不符合当时报名条件" : String.join("；", details);
        notificationRepository.insert(userId, "WAITLIST_SKIPPED", "候补递补被跳过",
                clip("《" + activity.title() + "》候补" + (ticket == null ? "" : "号 " + ticket)
                        + " 递补复核未通过：" + detailText + "。若报名仍开放，可重新报名或加入候补。"),
                activity.id(), null, now);
    }

    @Transactional
    public Views.NotificationPage list(UserPrincipal actor, boolean unreadOnly, Integer rawPage, Integer rawSize) {
        int page = Paging.page(rawPage);
        int size = Paging.size(rawSize, 10);
        long total = notificationRepository.count(actor.getId(), unreadOnly);
        List<Views.NotificationView> items = notificationRepository.findPage(
                actor.getId(), unreadOnly, size, Paging.offset(page, size));
        return new Views.NotificationPage(items, total, page, size, notificationRepository.unreadCount(actor.getId()));
    }

    public long unreadCount(UserPrincipal actor) {
        return notificationRepository.unreadCount(actor.getId());
    }

    @Transactional
    public long markRead(UserPrincipal actor, long notificationId) {
        LocalDateTime now = now();
        int changed = notificationRepository.markRead(actor.getId(), notificationId, now);
        if (changed == 0 && !notificationRepository.existsForUser(actor.getId(), notificationId)) {
            throw ApiException.notFound("NOTIFICATION_NOT_FOUND", "消息不存在");
        }
        return notificationRepository.unreadCount(actor.getId());
    }

    @Transactional
    public long markAllRead(UserPrincipal actor) {
        notificationRepository.markAllRead(actor.getId(), now());
        return 0L;
    }

    /**
     * Sends reminders for activities starting within the configured window and
     * for waitlisted students whose registration deadline is approaching.
     */
    @Scheduled(fixedDelayString = "${app.reminders.interval-ms:300000}",
            initialDelayString = "${app.reminders.initial-delay-ms:60000}")
    @Transactional
    public void sendDueReminders() {
        if (!remindersEnabled) {
            return;
        }
        LocalDateTime now = now();
        LocalDateTime horizon = now.plusHours(windowHours);
        int created = 0;
        for (Activity activity : activityRepository.findApprovedUpcoming(now)) {
            boolean startingSoon = !activity.startAt().isAfter(horizon);
            boolean registrationClosingSoon = !now.isBefore(activity.regStartAt())
                    && now.isBefore(activity.regEndAt()) && !activity.regEndAt().isAfter(horizon);
            if (!startingSoon && !registrationClosingSoon) {
                continue;
            }
            List<Participation> rows = participationRepository.findByActivity(activity.id());
            if (startingSoon) {
                for (Participation row : rows) {
                    if (row.status() != ParticipationStatus.CONFIRMED) {
                        continue;
                    }
                    notificationRepository.insertIgnore(row.studentId(), "ACTIVITY_STARTING_SOON", "活动即将开始",
                            clip("《" + activity.title() + "》将于 " + TIME_FORMAT.format(activity.startAt())
                                    + " 在 " + activity.location() + " 开始，请准时参加。"),
                            activity.id(), "START:" + activity.id(), now);
                    created++;
                }
            }
            if (registrationClosingSoon) {
                for (Participation row : rows) {
                    if (row.status() != ParticipationStatus.WAITLISTED) {
                        continue;
                    }
                    notificationRepository.insertIgnore(row.studentId(), "REGISTRATION_CLOSING_SOON",
                            "报名即将截止",
                            clip("《" + activity.title() + "》报名将于 " + TIME_FORMAT.format(activity.regEndAt())
                                    + " 截止，请留意候补递补结果。"),
                            activity.id(), "REG_END:" + activity.id(), now);
                    created++;
                }
            }
        }
        if (created > 0) {
            log.info("Reminder scan considered {} recipient(s)", created);
        }
    }

    private static String clip(String text) {
        return text.length() <= MAX_BODY ? text : text.substring(0, MAX_BODY - 1) + "…";
    }

    private LocalDateTime now() {
        return LocalDateTime.now(clock).withNano(0);
    }
}
