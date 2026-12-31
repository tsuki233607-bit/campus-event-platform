package com.campus.event.service;

import com.campus.event.common.ApiException;
import com.campus.event.domain.Activity;
import com.campus.event.domain.AppUser;
import com.campus.event.domain.Campus;
import com.campus.event.domain.ConflictInfo;
import com.campus.event.domain.Enums.ActivityStatus;
import com.campus.event.domain.Enums.ParticipationStatus;
import com.campus.event.domain.Participation;
import com.campus.event.dto.Views;
import com.campus.event.repository.ActivityRepository;
import com.campus.event.repository.ParticipationRepository;
import com.campus.event.repository.UserRepository;
import com.campus.event.security.UserPrincipal;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * All writes that can change seat occupancy or queue state go through this
 * service. A single database transaction covers state change, waitlist scan
 * and audit log, so a crash can never leave a freed seat dangling.
 */
@Service
public class EnrollmentService {

    private static final int MAX_ATTEMPTS = 3;

    private final TransactionTemplate transactionTemplate;
    private final ActivityRepository activityRepository;
    private final ParticipationRepository participationRepository;
    private final UserRepository userRepository;
    private final NotificationService notificationService;
    private final Clock clock;
    private final long lockDelayMs;

    public EnrollmentService(PlatformTransactionManager transactionManager,
                             ActivityRepository activityRepository,
                             ParticipationRepository participationRepository,
                             UserRepository userRepository,
                             NotificationService notificationService,
                             Clock clock,
                             @Value("${app.lock-delay-ms:0}") long lockDelayMs) {
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        this.transactionTemplate.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
        this.transactionTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRED);
        this.activityRepository = activityRepository;
        this.participationRepository = participationRepository;
        this.userRepository = userRepository;
        this.notificationService = notificationService;
        this.clock = clock;
        this.lockDelayMs = lockDelayMs;
    }

    public Views.EnrollmentResult register(UserPrincipal actor, long activityId) {
        return withRetry(() -> transactionTemplate.execute(status ->
                registerInTransaction(actor.getId(), activityId)));
    }

    public Views.EnrollmentResult joinWaitlist(UserPrincipal actor, long activityId) {
        return withRetry(() -> transactionTemplate.execute(status ->
                joinWaitlistInTransaction(actor.getId(), activityId)));
    }

    public Views.EnrollmentResult cancelRegistration(UserPrincipal actor, long activityId) {
        return withRetry(() -> transactionTemplate.execute(status ->
                cancelInTransaction(actor.getId(), activityId)));
    }

    public Views.EnrollmentResult leaveWaitlist(UserPrincipal actor, long activityId) {
        return withRetry(() -> transactionTemplate.execute(status ->
                leaveWaitlistInTransaction(actor.getId(), activityId)));
    }

    private Views.EnrollmentResult registerInTransaction(long studentId, long activityId) {
        Activity activity = lockActivity(activityId);
        pauseAfterActivityLock();
        LocalDateTime now = now();
        Participation existing = participationRepository.findForUpdate(activityId, studentId).orElse(null);

        // Repeated clicks / retries return the current result and never consume another seat.
        if (existing != null && existing.status() == ParticipationStatus.CONFIRMED) {
            return result("ALREADY_REGISTERED", "你已报名该活动，无需重复提交", activityId,
                    existing.status(), existing.queueTicket(), existing.updatedAt());
        }
        if (existing != null && existing.status() == ParticipationStatus.WAITLISTED) {
            return result("ALREADY_WAITLISTED", "你已在候补队列中，当前排队号为 " + existing.queueTicket(),
                    activityId, existing.status(), existing.queueTicket(), existing.updatedAt());
        }

        ensureApproved(activity);
        ensureRegistrationWindow(activity, now);
        AppUser student = lockStudent(studentId);
        ensureAccountEnabled(student);
        ensureBasicEligibility(student, activity);
        ensureNoTimeConflict(student.id(), activity);

        int confirmed = participationRepository.countConfirmed(activityId);
        if (confirmed >= activity.capacity()) {
            throw ApiException.conflict("FULL", "名额已满，可加入候补队列");
        }

        applyStatus(existing, activityId, studentId, ParticipationStatus.CONFIRMED, null, now);
        log(activityId, studentId, studentId, "REGISTER",
                existing == null ? null : existing.status().name(), "CONFIRMED", null, "报名成功", now);
        return result("REGISTERED", "报名成功", activityId, ParticipationStatus.CONFIRMED, null, now);
    }

    private Views.EnrollmentResult joinWaitlistInTransaction(long studentId, long activityId) {
        Activity activity = lockActivity(activityId);
        pauseAfterActivityLock();
        LocalDateTime now = now();
        Participation existing = participationRepository.findForUpdate(activityId, studentId).orElse(null);

        if (existing != null && existing.status() == ParticipationStatus.CONFIRMED) {
            return result("ALREADY_REGISTERED", "你已成功报名该活动，无需加入候补", activityId,
                    existing.status(), existing.queueTicket(), existing.updatedAt());
        }
        if (existing != null && existing.status() == ParticipationStatus.WAITLISTED) {
            return result("ALREADY_WAITLISTED", "你已在候补队列中，当前排队号为 " + existing.queueTicket(),
                    activityId, existing.status(), existing.queueTicket(), existing.updatedAt());
        }

        ensureApproved(activity);
        ensureRegistrationWindow(activity, now);
        AppUser student = lockStudent(studentId);
        ensureAccountEnabled(student);
        ensureBasicEligibility(student, activity);
        ensureNoTimeConflict(student.id(), activity);

        int confirmed = participationRepository.countConfirmed(activityId);
        if (confirmed < activity.capacity()) {
            throw ApiException.conflict("NOT_FULL", "当前仍有名额，请直接报名，无需加入候补");
        }

        long ticket = participationRepository.nextQueueTicket(activityId);
        if (existing == null) {
            participationRepository.insert(activityId, studentId, ParticipationStatus.WAITLISTED,
                    ticket, now);
        } else {
            participationRepository.updateStatusAndTicket(existing.id(), ParticipationStatus.WAITLISTED,
                    ticket, now);
        }
        log(activityId, studentId, studentId, "WAITLIST_JOIN",
                existing == null ? null : existing.status().name(), "WAITLISTED", null,
                "加入候补，排队号 " + ticket, now);
        return result("WAITLISTED", "已加入候补，当前排队号为 " + ticket, activityId,
                ParticipationStatus.WAITLISTED, ticket, now);
    }

    private Views.EnrollmentResult cancelInTransaction(long studentId, long activityId) {
        Activity activity = lockActivity(activityId);
        pauseAfterActivityLock();
        LocalDateTime now = now();
        Participation existing = participationRepository.findForUpdate(activityId, studentId)
                .orElseThrow(() -> ApiException.notFound("REGISTRATION_NOT_FOUND", "未找到该活动的报名记录"));

        // Idempotent replay: cancelled stays cancelled and never dispatches again.
        if (existing.status() == ParticipationStatus.CANCELLED) {
            return result("ALREADY_CANCELLED", "报名已取消，无需重复操作", activityId,
                    existing.status(), existing.queueTicket(), existing.updatedAt());
        }
        if (existing.status() != ParticipationStatus.CONFIRMED) {
            throw ApiException.conflict("NOT_CONFIRMED", "当前没有可取消的有效报名");
        }
        ensureApproved(activity);
        ensureRegistrationWindow(activity, now);

        participationRepository.updateStatus(existing.id(), ParticipationStatus.CANCELLED, now);
        log(activityId, studentId, studentId, "CANCEL", "CONFIRMED", "CANCELLED", null,
                "取消已确认报名", now);
        dispatchWaitlist(activity, studentId, now);
        return result("CANCELLED", "已取消报名", activityId, ParticipationStatus.CANCELLED, null, now);
    }

    private Views.EnrollmentResult leaveWaitlistInTransaction(long studentId, long activityId) {
        Activity activity = lockActivity(activityId);
        pauseAfterActivityLock();
        LocalDateTime now = now();
        Participation existing = participationRepository.findForUpdate(activityId, studentId)
                .orElseThrow(() -> ApiException.notFound("WAITLIST_NOT_FOUND", "未找到该活动的候补记录"));
        if (existing.status() == ParticipationStatus.WITHDRAWN) {
            return result("ALREADY_WITHDRAWN", "已退出候补，无需重复操作", activityId,
                    existing.status(), existing.queueTicket(), existing.updatedAt());
        }
        if (existing.status() != ParticipationStatus.WAITLISTED) {
            throw ApiException.conflict("NOT_WAITLISTED", "当前没有可退出的候补");
        }
        ensureApproved(activity);
        ensureRegistrationWindow(activity, now);

        participationRepository.updateStatus(existing.id(), ParticipationStatus.WITHDRAWN, now);
        log(activityId, studentId, studentId, "WAITLIST_WITHDRAW", "WAITLISTED", "WITHDRAWN", null,
                "主动退出候补，原排队号 " + existing.queueTicket(), now);
        return result("WITHDRAWN", "已退出候补", activityId, ParticipationStatus.WITHDRAWN,
                existing.queueTicket(), now);
    }

    /**
     * Must be called while the activity row lock is held by the same transaction.
     * Each candidate's student row is locked in ascending ticket order, then all
     * current eligibility rules are checked again. The first eligible candidate
     * receives the seat; skipped candidates and the promotion share this commit.
     */
    private void dispatchWaitlist(Activity activity, long operatorId, LocalDateTime now) {
        long activityId = activity.id();
        if (participationRepository.countConfirmed(activityId) >= activity.capacity()) {
            return;
        }
        List<Campus> allowedCampuses = activityRepository.findAllowedCampuses(activityId);
        List<Participation> queue = participationRepository.findWaitlistedForUpdate(activityId);
        for (Participation entry : queue) {
            AppUser candidate = userRepository.findByIdForUpdate(entry.studentId()).orElse(null);
            List<String> reasons = new ArrayList<>();
            List<String> details = new ArrayList<>();

            if (now.isBefore(activity.regStartAt()) || !now.isBefore(activity.regEndAt())) {
                reasons.add("WINDOW_CLOSED");
                details.add("报名窗口已关闭");
            }
            if (candidate == null || !candidate.enabled()) {
                reasons.add("ACCOUNT_DISABLED");
                details.add("账号已停用");
            }
            if (candidate != null) {
                if (candidate.grade() == null || candidate.grade() < activity.gradeMin()
                        || candidate.grade() > activity.gradeMax()) {
                    reasons.add("GRADE_MISMATCH");
                    details.add("年级不符合要求（限" + gradeRangeText(activity) + "）");
                }
                boolean campusAllowed = allowedCampuses.stream().anyMatch(c -> c.id() == candidate.campusId());
                if (!campusAllowed) {
                    reasons.add("CAMPUS_NOT_ALLOWED");
                    details.add("所属校区不在允许报名范围内");
                }
                Optional<ConflictInfo> conflict = participationRepository.findConflict(
                        candidate.id(), activity.startAt(), activity.endAt());
                if (conflict.isPresent()) {
                    reasons.add("TIME_CONFLICT");
                    details.add("与已报名的《" + conflict.get().title() + "》时间冲突");
                }
            }

            if (!reasons.isEmpty()) {
                participationRepository.updateStatus(entry.id(), ParticipationStatus.SKIPPED, now);
                log(activityId, operatorId, entry.studentId(), "PROMOTE_SKIP", "WAITLISTED", "SKIPPED",
                        String.join(",", reasons),
                        "候补号 " + entry.queueTicket() + "：" + String.join("；", details), now);
                if (candidate != null) {
                    notificationService.notifyWaitlistSkipped(entry.studentId(), activity,
                            entry.queueTicket(), details, now);
                }
                continue;
            }

            if (participationRepository.countConfirmed(activityId) >= activity.capacity()) {
                return;
            }
            participationRepository.updateStatus(entry.id(), ParticipationStatus.CONFIRMED, now);
            log(activityId, operatorId, entry.studentId(), "PROMOTE", "WAITLISTED", "CONFIRMED", null,
                    "候补号 " + entry.queueTicket() + " 复核通过，递补成功", now);
            notificationService.notifyWaitlistPromoted(entry.studentId(), activity, entry.queueTicket(), now);
            return;
        }
    }

    private void applyStatus(Participation existing, long activityId, long studentId,
                             ParticipationStatus target, Long ticket, LocalDateTime now) {
        if (existing == null) {
            participationRepository.insert(activityId, studentId, target, ticket, now);
        } else if (ticket != null) {
            participationRepository.updateStatusAndTicket(existing.id(), target, ticket, now);
        } else {
            participationRepository.updateStatus(existing.id(), target, now);
        }
    }

    private Activity lockActivity(long activityId) {
        return activityRepository.findByIdForUpdate(activityId)
                .orElseThrow(() -> ApiException.notFound("ACTIVITY_NOT_FOUND", "活动不存在"));
    }

    private AppUser lockStudent(long studentId) {
        return userRepository.findByIdForUpdate(studentId)
                .orElseThrow(() -> ApiException.unauthorized("UNAUTHORIZED", "用户不存在"));
    }

    private void ensureApproved(Activity activity) {
        if (activity.status() != ActivityStatus.APPROVED) {
            throw ApiException.conflict("ACTIVITY_NOT_AVAILABLE", "活动尚未发布，暂时不能操作");
        }
    }

    private void ensureRegistrationWindow(Activity activity, LocalDateTime now) {
        if (now.isBefore(activity.regStartAt())) {
            throw ApiException.conflict("WINDOW_NOT_OPEN", "报名尚未开始");
        }
        if (!now.isBefore(activity.regEndAt())) {
            throw ApiException.conflict("WINDOW_CLOSED", "报名已截止");
        }
    }

    private void ensureAccountEnabled(AppUser student) {
        if (!student.enabled()) {
            throw ApiException.conflict("ACCOUNT_DISABLED", "账号已停用，暂时不能报名");
        }
    }

    private void ensureBasicEligibility(AppUser student, Activity activity) {
        if (student.grade() == null || student.grade() < activity.gradeMin()
                || student.grade() > activity.gradeMax()) {
            throw ApiException.conflict("GRADE_MISMATCH",
                    "该活动仅限" + gradeRangeText(activity) + "，你的年级不符合要求");
        }
        List<Campus> allowed = activityRepository.findAllowedCampuses(activity.id());
        boolean allowedCampus = allowed.stream().anyMatch(c -> c.id() == student.campusId());
        if (!allowedCampus) {
            String names = allowed.stream().map(Campus::name).collect(Collectors.joining("、"));
            throw ApiException.conflict("CAMPUS_NOT_ALLOWED",
                    "该活动仅允许" + names + "学生报名，你所在校区不在范围内");
        }
    }

    private void ensureNoTimeConflict(long studentId, Activity activity) {
        Optional<ConflictInfo> conflict = participationRepository.findConflict(
                studentId, activity.startAt(), activity.endAt());
        if (conflict.isPresent()) {
            throw ApiException.conflict("TIME_CONFLICT",
                    "与已报名活动《" + conflict.get().title() + "》时间冲突");
        }
    }

    private static String gradeRangeText(Activity activity) {
        if (activity.gradeMin() == activity.gradeMax()) {
            return activity.gradeMin() + "年级";
        }
        return activity.gradeMin() + "至" + activity.gradeMax() + "年级";
    }

    private void log(long activityId, long operatorId, long studentId, String action,
                     String fromStatus, String toStatus, String reasonCode, String detail, LocalDateTime now) {
        participationRepository.insertLog(UUID.randomUUID().toString(), activityId, operatorId, studentId,
                action, fromStatus, toStatus, reasonCode, detail, now);
    }

    private Views.EnrollmentResult result(String code, String message, long activityId,
                                          ParticipationStatus status, Long ticket, LocalDateTime changedAt) {
        return new Views.EnrollmentResult(code, message, activityId, status, ticket, changedAt);
    }

    /**
     * Test profiles can set a short delay after the activity row lock. This makes
     * competing HTTP requests overlap in the critical section instead of merely
     * starting together. Production configuration leaves it at zero.
     */
    private void pauseAfterActivityLock() {
        if (lockDelayMs <= 0) {
            return;
        }
        try {
            Thread.sleep(lockDelayMs);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw ApiException.conflict("INTERRUPTED", "请求被中断，请重试");
        }
    }

    private <T> T withRetry(Supplier<T> work) {
        for (int attempt = 1; ; attempt++) {
            try {
                T value = work.get();
                if (value == null) {
                    throw new IllegalStateException("Transactional operation returned no result");
                }
                return value;
            } catch (ConcurrencyFailureException ex) {
                if (attempt >= MAX_ATTEMPTS) {
                    throw ApiException.conflict("CONCURRENCY_BUSY", "当前提交人数较多，请稍后重试");
                }
                try {
                    Thread.sleep(15L * attempt);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    throw ApiException.conflict("INTERRUPTED", "请求被中断，请重试");
                }
            }
        }
    }

    private LocalDateTime now() {
        return LocalDateTime.now(clock).withNano(0);
    }
}
