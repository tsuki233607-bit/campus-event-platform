package com.campus.event.service;

import com.campus.event.common.ApiException;
import com.campus.event.domain.Activity;
import com.campus.event.domain.AppUser;
import com.campus.event.domain.Campus;
import com.campus.event.domain.Enums.ActivityStatus;
import com.campus.event.domain.Enums.ParticipationStatus;
import com.campus.event.domain.Participation;
import com.campus.event.domain.Tag;
import com.campus.event.dto.Views;
import com.campus.event.repository.ActivityRepository;
import com.campus.event.repository.ParticipationRepository;
import com.campus.event.repository.ReferenceRepository;
import com.campus.event.repository.UserRepository;
import com.campus.event.security.UserPrincipal;
import com.campus.event.common.Paging;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
public class ActivityService {

    private static final int MAX_CAPACITY = 5000;
    private static final int MAX_TAGS = 20;
    private static final int MAX_LOCATION = 160;
    private static final int MAX_CONTACT = 160;

    private final ActivityRepository activityRepository;
    private final ParticipationRepository participationRepository;
    private final ReferenceRepository referenceRepository;
    private final UserRepository userRepository;
    private final NotificationService notificationService;
    private final Clock clock;

    public ActivityService(ActivityRepository activityRepository,
                           ParticipationRepository participationRepository,
                           ReferenceRepository referenceRepository,
                           UserRepository userRepository,
                           NotificationService notificationService,
                           Clock clock) {
        this.activityRepository = activityRepository;
        this.participationRepository = participationRepository;
        this.referenceRepository = referenceRepository;
        this.userRepository = userRepository;
        this.notificationService = notificationService;
        this.clock = clock;
    }

    public List<Views.ActivityView> listForOrganizer(UserPrincipal actor) {
        return activityRepository.findByOrganizer(actor.getId()).stream().map(this::toView).toList();
    }

    public List<Views.ActivityView> listForAdmin(UserPrincipal actor, ActivityStatus status) {
        return activityRepository.findByCampus(actor.getCampusId(), status).stream().map(this::toView).toList();
    }

    public Views.ActivityPage pageForOrganizer(UserPrincipal actor, String rawKeyword, String rawStatus,
                                               Integer rawPage, Integer rawSize) {
        String keyword = normalizeKeyword(rawKeyword);
        ActivityStatus status = parseStatus(rawStatus);
        int page = Paging.page(rawPage);
        int size = Paging.size(rawSize, 6);
        long total = activityRepository.countByOrganizer(actor.getId(), keyword, status);
        List<Views.ActivityView> items = activityRepository
                .searchByOrganizer(actor.getId(), keyword, status, size, Paging.offset(page, size))
                .stream().map(this::toView).toList();
        Map<String, Long> counts = emptyStatusCounts();
        counts.putAll(activityRepository.countByOrganizerGrouped(actor.getId(), keyword));
        return new Views.ActivityPage(items, total, page, size, counts);
    }

    public Views.ActivityPage pageForAdmin(UserPrincipal actor, String rawKeyword, String rawStatus,
                                           Integer rawPage, Integer rawSize) {
        String keyword = normalizeKeyword(rawKeyword);
        ActivityStatus status = parseStatus(rawStatus);
        int page = Paging.page(rawPage);
        int size = Paging.size(rawSize, 6);
        long total = activityRepository.countByCampus(actor.getCampusId(), keyword, status);
        List<Views.ActivityView> items = activityRepository
                .searchByCampus(actor.getCampusId(), keyword, status, size, Paging.offset(page, size))
                .stream().map(this::toView).toList();
        Map<String, Long> counts = emptyStatusCounts();
        counts.putAll(activityRepository.countByCampusGrouped(actor.getCampusId(), keyword));
        return new Views.ActivityPage(items, total, page, size, counts);
    }

    public Views.ActivityView getForOrganizer(UserPrincipal actor, long id) {
        Activity activity = activityRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound("ACTIVITY_NOT_FOUND", "活动不存在"));
        ensureOwner(actor, activity);
        return toView(activity);
    }

    public Views.ParticipantsView participants(UserPrincipal actor, long activityId) {
        Activity activity = activityRepository.findById(activityId)
                .orElseThrow(() -> ApiException.notFound("ACTIVITY_NOT_FOUND", "活动不存在"));
        ensureOwner(actor, activity);
        List<Participation> rows = participationRepository.findByActivity(activityId);
        List<Views.ParticipantView> participants = new ArrayList<>();
        for (Participation row : rows) {
            AppUser student = userRepository.findById(row.studentId()).orElse(null);
            if (student == null) {
                continue;
            }
            String reasonCode = null;
            String reasonDetail = null;
            if (row.status() == ParticipationStatus.SKIPPED) {
                var reason = participationRepository.findLatestReason(activityId, row.studentId()).orElse(null);
                if (reason != null) {
                    reasonCode = reason.reasonCode();
                    reasonDetail = reason.detail();
                }
            }
            participants.add(new Views.ParticipantView(student.id(), student.username(), student.campusName(),
                    student.grade(), row.status(), row.queueTicket(), row.updatedAt(),
                    reasonCode, reasonDetail));
        }
        return new Views.ParticipantsView(toView(activity), participants,
                participationRepository.findLogsByActivity(activityId));
    }

    @Transactional
    public Views.ActivityView create(UserPrincipal actor, Views.ActivityRequest request) {
        LocalDateTime now = now();
        NormalizedActivity n = validate(request, actor.getCampusId(), now);
        Activity draft = new Activity(0, actor.getId(), null, actor.getCampusId(), null,
                n.title(), n.description(), n.location(), n.contact(),
                n.startAt(), n.endAt(), n.regStartAt(), n.regEndAt(),
                n.capacity(), n.gradeMin(), n.gradeMax(), ActivityStatus.DRAFT, null, null, null, now);
        long id = activityRepository.insert(draft);
        activityRepository.replaceTags(id, n.tagIds());
        activityRepository.replaceAllowedCampuses(id, n.allowedCampusIds());
        return toView(findRequired(id));
    }

    @Transactional
    public Views.ActivityView update(UserPrincipal actor, long id, Views.ActivityRequest request) {
        Activity existing = lockRequired(id);
        ensureOwner(actor, existing);
        if (existing.status() != ActivityStatus.DRAFT && existing.status() != ActivityStatus.REJECTED) {
            throw ApiException.conflict("ACTIVITY_LOCKED", "待审核或已通过的活动不能修改");
        }
        LocalDateTime now = now();
        NormalizedActivity n = validate(request, actor.getCampusId(), now);
        Activity editable = new Activity(id, existing.organizerId(), existing.organizerName(),
                actor.getCampusId(), existing.campusName(), n.title(), n.description(), n.location(), n.contact(),
                n.startAt(), n.endAt(),
                n.regStartAt(), n.regEndAt(), n.capacity(), n.gradeMin(), n.gradeMax(),
                ActivityStatus.DRAFT, null, null, null, existing.createdAt());
        activityRepository.updateEditable(editable, now);
        activityRepository.replaceTags(id, n.tagIds());
        activityRepository.replaceAllowedCampuses(id, n.allowedCampusIds());
        return toView(findRequired(id));
    }

    @Transactional
    public Views.ActivityView submit(UserPrincipal actor, long id) {
        Activity activity = lockRequired(id);
        ensureOwner(actor, activity);
        if (activity.status() != ActivityStatus.DRAFT && activity.status() != ActivityStatus.REJECTED) {
            throw ApiException.conflict("INVALID_STATUS", "只有草稿或已驳回的活动可以提交审核");
        }
        LocalDateTime now = now();
        ensurePublishable(activity, now);
        activityRepository.updateStatus(id, ActivityStatus.PENDING, null, null, null, now);
        activityRepository.insertReview(id, actor.getId(), "SUBMIT", null, now);
        return toView(findRequired(id));
    }

    @Transactional
    public Views.ActivityView approve(UserPrincipal actor, long id) {
        Activity activity = lockRequired(id);
        ensureReviewerScope(actor, activity);
        if (activity.status() != ActivityStatus.PENDING) {
            throw ApiException.conflict("INVALID_STATUS", "该活动当前不在待审核状态");
        }
        LocalDateTime now = now();
        ensurePublishable(activity, now);
        activityRepository.updateStatus(id, ActivityStatus.APPROVED, null, actor.getId(), now, now);
        activityRepository.insertReview(id, actor.getId(), "APPROVE", null, now);
        notificationService.notifyActivityApproved(activity, now);
        return toView(findRequired(id));
    }

    @Transactional
    public Views.ActivityView reject(UserPrincipal actor, long id, String rawReason) {
        Activity activity = lockRequired(id);
        ensureReviewerScope(actor, activity);
        if (activity.status() != ActivityStatus.PENDING) {
            throw ApiException.conflict("INVALID_STATUS", "该活动当前不在待审核状态");
        }
        String reason = rawReason == null ? "" : rawReason.trim();
        if (reason.isEmpty()) {
            throw ApiException.badRequest("REJECT_REASON_REQUIRED", "驳回时必须填写原因");
        }
        if (reason.length() > 500) {
            throw ApiException.badRequest("REJECT_REASON_TOO_LONG", "驳回原因不能超过500字");
        }
        LocalDateTime now = now();
        activityRepository.updateStatus(id, ActivityStatus.REJECTED, reason, actor.getId(), now, now);
        activityRepository.insertReview(id, actor.getId(), "REJECT", reason, now);
        notificationService.notifyActivityRejected(activity, reason, now);
        return toView(findRequired(id));
    }

    public Views.ScoreBreakdown scoreOnly(List<String> interestNames, long studentCampusId,
                                          List<Views.AvailabilityInput> availability, List<String> tagNames,
                                          long activityCampusId, LocalDateTime startAt, LocalDateTime endAt) {
        return RecommendationCalculator.calculate(interestNames, studentCampusId, availability,
                tagNames, activityCampusId, startAt, endAt);
    }

    private void ensurePublishable(Activity activity, LocalDateTime now) {
        if (!activity.startAt().isAfter(now)) {
            throw ApiException.conflict("ACTIVITY_STARTED", "活动已经开始，不能再提交或通过审核");
        }
        if (!activity.regEndAt().isAfter(now)) {
            throw ApiException.conflict("WINDOW_CLOSED", "报名截止时间已过，请先调整活动与报名时间");
        }
    }

    private void ensureOwner(UserPrincipal actor, Activity activity) {
        if (activity.organizerId() != actor.getId()) {
            throw ApiException.forbidden("NOT_ACTIVITY_OWNER", "只能管理自己创建的活动");
        }
    }

    private void ensureReviewerScope(UserPrincipal actor, Activity activity) {
        if (activity.campusId() != actor.getCampusId()) {
            throw ApiException.forbidden("CROSS_CAMPUS_REVIEW", "只能审核本校区主办的活动");
        }
    }

    private Activity lockRequired(long id) {
        return activityRepository.findByIdForUpdate(id)
                .orElseThrow(() -> ApiException.notFound("ACTIVITY_NOT_FOUND", "活动不存在"));
    }

    private Activity findRequired(long id) {
        return activityRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound("ACTIVITY_NOT_FOUND", "活动不存在"));
    }

    private NormalizedActivity validate(Views.ActivityRequest request, long organizerCampusId, LocalDateTime now) {
        if (request == null) {
            throw ApiException.badRequest("BAD_REQUEST", "请填写活动信息");
        }
        String title = request.title() == null ? "" : request.title().trim();
        String description = request.description() == null ? "" : request.description().trim();
        String location = request.location() == null ? "" : request.location().trim();
        String contact = request.contact() == null ? "" : request.contact().trim();
        if (title.length() < 2 || title.length() > 120) {
            throw field("INVALID_TITLE", "活动主题需为2至120个字");
        }
        if (description.isEmpty() || description.length() > 3000) {
            throw field("INVALID_DESCRIPTION", "活动说明不能为空，且不超过3000字");
        }
        if (location.isEmpty() || location.length() > MAX_LOCATION) {
            throw field("INVALID_LOCATION", "活动地点不能为空，且不超过160个字");
        }
        if (contact.isEmpty() || contact.length() > MAX_CONTACT) {
            throw field("INVALID_CONTACT", "咨询方式不能为空，且不超过160个字");
        }
        if (request.campusId() != null && request.campusId() != organizerCampusId) {
            throw ApiException.forbidden("CROSS_CAMPUS_ACTIVITY", "只能在本校区创建活动");
        }
        LocalDateTime startAt = request.startAt();
        LocalDateTime endAt = request.endAt();
        LocalDateTime regStartAt = request.regStartAt();
        LocalDateTime regEndAt = request.regEndAt();
        if (startAt == null || endAt == null || regStartAt == null || regEndAt == null) {
            throw field("INVALID_TIME", "请完整填写活动时间与报名起止时间");
        }
        if (!startAt.isBefore(endAt)) {
            throw field("INVALID_TIME", "活动结束时间必须晚于开始时间");
        }
        if (!regStartAt.isBefore(regEndAt)) {
            throw field("INVALID_TIME", "报名截止时间必须晚于报名开始时间");
        }
        if (regEndAt.isAfter(startAt)) {
            throw field("INVALID_TIME", "报名截止时间不能晚于活动开始时间");
        }
        if (!startAt.isAfter(now) || !regEndAt.isAfter(now)) {
            throw field("INVALID_TIME", "活动与报名窗口必须安排在未来的时间");
        }
        if (request.capacity() == null || request.capacity() < 1 || request.capacity() > MAX_CAPACITY) {
            throw field("INVALID_CAPACITY", "名额必须为1至" + MAX_CAPACITY + "的整数");
        }
        if (request.gradeMin() == null || request.gradeMax() == null
                || request.gradeMin() < 1 || request.gradeMax() > 4 || request.gradeMin() > request.gradeMax()) {
            throw field("INVALID_GRADE_RANGE", "年级范围必须位于1至4年级之间，且起始年级不大于结束年级");
        }

        List<Long> tagIds = distinctNonNull(request.tagIds());
        if (tagIds.size() > MAX_TAGS) {
            throw field("TOO_MANY_TAGS", "每场活动最多选择" + MAX_TAGS + "个兴趣标签");
        }
        List<Tag> existingTags = referenceRepository.findTagsByIds(tagIds);
        if (existingTags.size() != tagIds.size()) {
            throw field("UNKNOWN_TAG", "选择的兴趣标签不存在，请刷新后重试");
        }

        List<Long> allowedCampusIds = distinctNonNull(request.allowedCampusIds());
        if (allowedCampusIds.isEmpty()) {
            throw field("INVALID_ALLOWED_CAMPUSES", "至少选择一个允许报名的校区");
        }
        if (referenceRepository.findCampusesByIds(allowedCampusIds).size() != allowedCampusIds.size()) {
            throw field("UNKNOWN_CAMPUS", "允许报名的校区不存在，请刷新后重试");
        }
        if (!allowedCampusIds.contains(organizerCampusId)) {
            throw field("HOST_CAMPUS_REQUIRED", "允许报名的校区必须包含活动举办校区");
        }

        return new NormalizedActivity(title, description, location, contact, startAt.truncatedTo(ChronoUnit.MINUTES),
                endAt.truncatedTo(ChronoUnit.MINUTES), regStartAt.truncatedTo(ChronoUnit.MINUTES),
                regEndAt.truncatedTo(ChronoUnit.MINUTES), request.capacity(), request.gradeMin(),
                request.gradeMax(), tagIds, allowedCampusIds);
    }

    private static ApiException field(String code, String message) {
        return ApiException.badRequest(code, message);
    }

    private static List<Long> distinctNonNull(List<Long> input) {
        if (input == null) {
            return List.of();
        }
        LinkedHashSet<Long> set = new LinkedHashSet<>();
        for (Long value : input) {
            if (value != null) {
                set.add(value);
            }
        }
        return new ArrayList<>(set);
    }

    private LocalDateTime now() {
        return LocalDateTime.now(clock).withNano(0);
    }

    private String normalizeKeyword(String raw) {
        String keyword = raw == null ? "" : raw.trim();
        if (keyword.length() > 50) {
            throw ApiException.badRequest("KEYWORD_TOO_LONG", "搜索关键词不能超过50个字符");
        }
        return keyword;
    }

    private static ActivityStatus parseStatus(String raw) {
        if (raw == null || raw.isBlank() || "ALL".equalsIgnoreCase(raw.trim())) {
            return null;
        }
        try {
            return ActivityStatus.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw ApiException.badRequest("INVALID_STATUS_FILTER", "活动状态筛选值不合法");
        }
    }

    private static Map<String, Long> emptyStatusCounts() {
        Map<String, Long> counts = new java.util.LinkedHashMap<>();
        for (ActivityStatus status : ActivityStatus.values()) {
            counts.put(status.name(), 0L);
        }
        return counts;
    }

    private static String phaseOf(Activity activity, LocalDateTime now) {
        if (now.isBefore(activity.startAt())) {
            return "UPCOMING";
        }
        if (now.isBefore(activity.endAt())) {
            return "ONGOING";
        }
        return "ENDED";
    }

    private Views.ActivityView toView(Activity a) {
        List<Tag> tags = activityRepository.findTags(a.id());
        List<Campus> allowed = activityRepository.findAllowedCampuses(a.id());
        int confirmed = participationRepository.countConfirmed(a.id());
        int waiting = participationRepository.countByStatus(a.id(), ParticipationStatus.WAITLISTED);
        List<Views.ReviewItem> reviews = activityRepository.findReviews(a.id());
        return new Views.ActivityView(a.id(), a.organizerId(), a.organizerName(), a.campusId(), a.campusName(),
                a.title(), a.description(), a.location(), a.contact(), a.startAt(), a.endAt(),
                a.regStartAt(), a.regEndAt(),
                a.capacity(), a.gradeMin(), a.gradeMax(), a.status(), phaseOf(a, now()), a.rejectReason(), a.reviewedAt(),
                a.createdAt(), tags, allowed, confirmed, waiting, Math.max(0, a.capacity() - confirmed), reviews);
    }

    private record NormalizedActivity(
            String title, String description, String location, String contact,
            LocalDateTime startAt, LocalDateTime endAt,
            LocalDateTime regStartAt, LocalDateTime regEndAt, int capacity, int gradeMin, int gradeMax,
            List<Long> tagIds, List<Long> allowedCampusIds
    ) {
    }
}
