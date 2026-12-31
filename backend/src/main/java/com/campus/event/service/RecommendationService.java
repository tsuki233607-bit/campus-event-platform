package com.campus.event.service;

import com.campus.event.common.ApiException;
import com.campus.event.common.Paging;
import com.campus.event.domain.Activity;
import com.campus.event.domain.AppUser;
import com.campus.event.domain.Campus;
import com.campus.event.domain.Enums.ParticipationStatus;
import com.campus.event.domain.Participation;
import com.campus.event.domain.Tag;
import com.campus.event.dto.Views;
import com.campus.event.repository.ActivityRepository;
import com.campus.event.repository.ParticipationRepository;
import com.campus.event.repository.ReferenceRepository;
import com.campus.event.repository.UserRepository;
import com.campus.event.security.UserPrincipal;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Locale;

@Service
public class RecommendationService {

    private final ActivityRepository activityRepository;
    private final ParticipationRepository participationRepository;
    private final UserRepository userRepository;
    private final ReferenceRepository referenceRepository;
    private final Clock clock;

    public RecommendationService(ActivityRepository activityRepository,
                                 ParticipationRepository participationRepository,
                                 UserRepository userRepository,
                                 ReferenceRepository referenceRepository,
                                 Clock clock) {
        this.activityRepository = activityRepository;
        this.participationRepository = participationRepository;
        this.userRepository = userRepository;
        this.referenceRepository = referenceRepository;
        this.clock = clock;
    }

    public List<Views.RecommendationView> recommendFor(UserPrincipal principal) {
        AppUser student = userRepository.findById(principal.getId())
                .orElseThrow(() -> ApiException.unauthorized("UNAUTHORIZED", "用户不存在"));
        LocalDateTime now = LocalDateTime.now(clock).withNano(0);

        List<String> interestNames = userRepository.findInterestTags(student.id()).stream().map(Tag::name).toList();
        List<Views.AvailabilityInput> availability = userRepository.findAvailabilities(student.id()).stream()
                .map(slot -> new Views.AvailabilityInput(slot.startAt(), slot.endAt())).toList();
        Map<Long, Participation> myParticipations = new HashMap<>();
        for (Participation participation : participationRepository.findByStudent(student.id())) {
            myParticipations.put(participation.activityId(), participation);
        }
        List<Activity> confirmedActivities = new ArrayList<>();
        for (Long confirmedId : participationRepository.findConfirmedActivityIds(student.id())) {
            activityRepository.findById(confirmedId).ifPresent(confirmedActivities::add);
        }

        List<Views.RecommendationView> result = new ArrayList<>();
        for (Activity activity : activityRepository.findApprovedUpcoming(now)) {
            List<Tag> tags = activityRepository.findTags(activity.id());
            List<String> tagNames = tags.stream().map(Tag::name).toList();
            List<Campus> allowedCampuses = activityRepository.findAllowedCampuses(activity.id());
            Views.ScoreBreakdown score = RecommendationCalculator.calculate(interestNames, student.campusId(),
                    availability, tagNames, activity.campusId(), activity.startAt(), activity.endAt());

            int confirmed = participationRepository.countConfirmed(activity.id());
            int waitlisted = participationRepository.countByStatus(activity.id(), ParticipationStatus.WAITLISTED);
            boolean full = confirmed >= activity.capacity();
            Participation mine = myParticipations.get(activity.id());

            List<String> blockers = new ArrayList<>();
            boolean gradeOk = student.grade() != null && student.grade() >= activity.gradeMin()
                    && student.grade() <= activity.gradeMax();
            boolean campusOk = allowedCampuses.stream().anyMatch(c -> c.id() == student.campusId());
            boolean eligible = gradeOk && campusOk;
            if (!gradeOk) {
                blockers.add("仅限" + gradeRange(activity) + "，你当前为"
                        + (student.grade() == null ? "未填写年级" : student.grade() + "年级"));
            }
            if (!campusOk) {
                StringBuilder names = new StringBuilder();
                for (int i = 0; i < allowedCampuses.size(); i++) {
                    if (i > 0) {
                        names.append("、");
                    }
                    names.append(allowedCampuses.get(i).name());
                }
                blockers.add("仅面向" + names + "学生，你当前属于" + student.campusName());
            }
            Activity conflict = confirmedActivities.stream()
                    .filter(other -> other.id() != activity.id()
                            && other.startAt().isBefore(activity.endAt())
                            && other.endAt().isAfter(activity.startAt()))
                    .findFirst().orElse(null);
            if (conflict != null) {
                blockers.add("与已报名活动《" + conflict.title() + "》时间冲突");
            }

            boolean registrationOpen = !now.isBefore(activity.regStartAt()) && now.isBefore(activity.regEndAt());
            String actionState;
            // Closed windows dominate the action state: even an existing confirmation or
            // waitlist entry can no longer be cancelled/withdrawn after the deadline.
            // The card still shows myStatus and queue ticket, while the button becomes
            // a disabled "报名已截止" label.
            if (now.isBefore(activity.regStartAt())) {
                actionState = "NOT_OPEN";
            } else if (!now.isBefore(activity.regEndAt())) {
                actionState = "CLOSED";
            } else if (mine != null && mine.status() == ParticipationStatus.CONFIRMED) {
                actionState = "CONFIRMED";
            } else if (mine != null && mine.status() == ParticipationStatus.WAITLISTED) {
                actionState = "WAITLISTED";
            } else if (!eligible) {
                actionState = "INELIGIBLE";
            } else if (conflict != null) {
                actionState = "TIME_CONFLICT";
            } else if (full) {
                actionState = "FULL_WAITLISTABLE";
            } else {
                actionState = "AVAILABLE";
            }

            result.add(new Views.RecommendationView(
                    activity.id(), activity.title(), activity.description(), activity.location(), activity.contact(),
                    activity.campusId(), activity.campusName(),
                    activity.organizerName(), activity.startAt(), activity.endAt(), activity.regStartAt(),
                    activity.regEndAt(), activity.capacity(), confirmed, waitlisted, Math.max(0, activity.capacity() - confirmed),
                    tags, allowedCampuses, activity.gradeMin(), activity.gradeMax(),
                    score.interestScore(), score.campusScore(), score.timeScore(), score.totalScore(),
                    String.join("；", score.details()), score.details(), actionState, blockers,
                    mine == null ? null : mine.status(), mine == null ? null : mine.queueTicket(),
                    eligible, conflict != null, full, registrationOpen));
        }

        result.sort(Comparator.comparing(Views.RecommendationView::totalScore).reversed()
                .thenComparing(Views.RecommendationView::startAt)
                .thenComparing(Views.RecommendationView::id));
        return result;
    }

    /**
     * Filters and pages the already-ranked recommendation list. Scores always
     * cover every eligible upcoming activity; only the presented slice changes.
     */
    public Views.RecommendationPage recommendPage(UserPrincipal principal, String rawKeyword, Long campusId,
                                                  Long tagId, LocalDate dateFrom, LocalDate dateTo,
                                                  String rawSort, String rawScope, Integer rawPage, Integer rawSize) {
        if (dateFrom != null && dateTo != null && dateFrom.isAfter(dateTo)) {
            throw ApiException.badRequest("INVALID_DATE_RANGE", "开始日期不能晚于结束日期");
        }
        String keyword = rawKeyword == null ? "" : rawKeyword.trim();
        if (keyword.length() > 50) {
            throw ApiException.badRequest("KEYWORD_TOO_LONG", "搜索关键词不能超过50个字符");
        }
        String scope = rawScope == null || rawScope.isBlank() ? "all" : rawScope.trim().toLowerCase(Locale.ROOT);
        if (!List.of("all", "open", "mine").contains(scope)) {
            throw ApiException.badRequest("INVALID_SCOPE", "推荐范围筛选值不合法");
        }
        String sort = rawSort == null || rawSort.isBlank() ? "score" : rawSort.trim().toLowerCase(Locale.ROOT);
        if (!List.of("score", "deadline", "start").contains(sort)) {
            throw ApiException.badRequest("INVALID_SORT", "推荐排序方式不合法");
        }
        List<Views.RecommendationView> all = recommendFor(principal);
        long availableCount = all.stream()
                .filter(view -> List.of("AVAILABLE", "FULL_WAITLISTABLE").contains(view.actionState())).count();
        long mineCount = all.stream()
                .filter(view -> view.myStatus() == ParticipationStatus.CONFIRMED
                        || view.myStatus() == ParticipationStatus.WAITLISTED).count();
        String needle = keyword.toLowerCase(Locale.ROOT);
        Comparator<Views.RecommendationView> order = switch (sort) {
            case "deadline" -> Comparator.comparing(Views.RecommendationView::regEndAt)
                    .thenComparing(Views.RecommendationView::startAt).thenComparing(Views.RecommendationView::id);
            case "start" -> Comparator.comparing(Views.RecommendationView::startAt)
                    .thenComparing(Views.RecommendationView::regEndAt).thenComparing(Views.RecommendationView::id);
            default -> Comparator.comparing(Views.RecommendationView::totalScore).reversed()
                    .thenComparing(Views.RecommendationView::startAt).thenComparing(Views.RecommendationView::id);
        };
        List<Views.RecommendationView> filtered = all.stream()
                .filter(view -> campusId == null || view.campusId() == campusId)
                .filter(view -> tagId == null || view.tags().stream().anyMatch(tag -> tag.id() == tagId))
                .filter(view -> dateFrom == null || !view.startAt().toLocalDate().isBefore(dateFrom))
                .filter(view -> dateTo == null || !view.startAt().toLocalDate().isAfter(dateTo))
                .filter(view -> scopeAllows(scope, view))
                .filter(view -> needle.isEmpty() || matchesKeyword(view, needle))
                .sorted(order)
                .toList();
        int page = Paging.page(rawPage);
        int size = Paging.size(rawSize, 6);
        int fromIndex = Math.min(filtered.size(), Paging.offset(page, size));
        int toIndex = Math.min(filtered.size(), fromIndex + size);
        return new Views.RecommendationPage(filtered.subList(fromIndex, toIndex), filtered.size(), page, size,
                all.size(), availableCount, mineCount);
    }

    private static boolean scopeAllows(String scope, Views.RecommendationView view) {
        if ("open".equals(scope)) {
            return List.of("AVAILABLE", "FULL_WAITLISTABLE").contains(view.actionState());
        }
        if ("mine".equals(scope)) {
            return view.myStatus() == ParticipationStatus.CONFIRMED
                    || view.myStatus() == ParticipationStatus.WAITLISTED;
        }
        return true;
    }

    private static boolean matchesKeyword(Views.RecommendationView view, String needle) {
        if (contains(view.title(), needle) || contains(view.description(), needle)
                || contains(view.location(), needle) || contains(view.campusName(), needle)
                || contains(view.organizerName(), needle)) {
            return true;
        }
        return view.tags().stream().anyMatch(tag -> contains(tag.name(), needle));
    }

    private static boolean contains(String value, String needle) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(needle);
    }

    private static String gradeRange(Activity activity) {
        if (activity.gradeMin() == activity.gradeMax()) {
            return activity.gradeMin() + "年级";
        }
        return activity.gradeMin() + "至" + activity.gradeMax() + "年级";
    }
}
