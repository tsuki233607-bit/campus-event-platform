package com.campus.event.service;

import com.campus.event.common.ApiException;
import com.campus.event.domain.Activity;
import com.campus.event.domain.Campus;
import com.campus.event.domain.Enums.ActivityStatus;
import com.campus.event.domain.Enums.ParticipationStatus;
import com.campus.event.dto.Views;
import com.campus.event.repository.ActivityRepository;
import com.campus.event.repository.ParticipationRepository;
import com.campus.event.repository.ReferenceRepository;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Service
public class StatisticsService {

    private final ActivityRepository activityRepository;
    private final ParticipationRepository participationRepository;
    private final ReferenceRepository referenceRepository;
    private final Clock clock;

    public StatisticsService(ActivityRepository activityRepository,
                             ParticipationRepository participationRepository,
                             ReferenceRepository referenceRepository,
                             Clock clock) {
        this.activityRepository = activityRepository;
        this.participationRepository = participationRepository;
        this.referenceRepository = referenceRepository;
        this.clock = clock;
    }

    public Views.CampusStatistics statisticsForCampus(long campusId, LocalDate from, LocalDate to) {
        if (from != null && to != null && from.isAfter(to)) {
            throw ApiException.badRequest("INVALID_DATE_RANGE", "开始日期不能晚于结束日期");
        }
        Campus campus = referenceRepository.findCampus(campusId)
                .orElseThrow(() -> ApiException.notFound("CAMPUS_NOT_FOUND", "校区不存在"));
        List<Activity> all = activityRepository.findByCampus(campusId, null);
        LocalDateTime now = LocalDateTime.now(clock).withNano(0);
        int pending = 0;
        int capacityTotal = 0;
        int confirmedTotal = 0;
        int waitlistedTotal = 0;
        int cancelledTotal = 0;
        int withdrawnTotal = 0;
        int skippedTotal = 0;
        List<Views.ActivityStatRow> rows = new ArrayList<>();
        for (Activity activity : all) {
            if (activity.status() == ActivityStatus.PENDING) {
                pending++;
            }
            if (activity.status() != ActivityStatus.APPROVED) {
                continue;
            }
            LocalDate activityDate = activity.startAt().toLocalDate();
            if (from != null && activityDate.isBefore(from)) {
                continue;
            }
            if (to != null && activityDate.isAfter(to)) {
                continue;
            }
            int confirmed = participationRepository.countConfirmed(activity.id());
            int waitlisted = participationRepository.countByStatus(activity.id(), ParticipationStatus.WAITLISTED);
            int cancelled = participationRepository.countByStatus(activity.id(), ParticipationStatus.CANCELLED);
            int withdrawn = participationRepository.countByStatus(activity.id(), ParticipationStatus.WITHDRAWN);
            int skipped = participationRepository.countByStatus(activity.id(), ParticipationStatus.SKIPPED);
            capacityTotal += activity.capacity();
            confirmedTotal += confirmed;
            waitlistedTotal += waitlisted;
            cancelledTotal += cancelled;
            withdrawnTotal += withdrawn;
            skippedTotal += skipped;
            rows.add(new Views.ActivityStatRow(activity.id(), activity.title(), activity.startAt(), phaseOf(activity, now),
                    activity.capacity(), confirmed, waitlisted, cancelled, withdrawn, skipped,
                    Math.max(0, activity.capacity() - confirmed),
                    ratio(confirmed, activity.capacity())));
        }
        return new Views.CampusStatistics(campusId, campus.name(), rows.size(), pending,
                capacityTotal, confirmedTotal, waitlistedTotal, cancelledTotal, withdrawnTotal, skippedTotal,
                ratio(confirmedTotal, capacityTotal), rows, from, to);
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

    private static BigDecimal ratio(int numerator, int denominator) {
        if (denominator <= 0) {
            return BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
        }
        return BigDecimal.valueOf(numerator).divide(BigDecimal.valueOf(denominator), 4, RoundingMode.HALF_UP);
    }
}
