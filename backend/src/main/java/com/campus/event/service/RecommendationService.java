package com.campus.event.service;

import com.campus.event.common.ApiException;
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
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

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
                    activity.id(), activity.title(), activity.description(), activity.campusId(), activity.campusName(),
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

    private static String gradeRange(Activity activity) {
        if (activity.gradeMin() == activity.gradeMax()) {
            return activity.gradeMin() + "年级";
        }
        return activity.gradeMin() + "至" + activity.gradeMax() + "年级";
    }
}
