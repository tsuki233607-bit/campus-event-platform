package com.campus.event.service;

import com.campus.event.dto.Views;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Pure, deterministic scoring rules. No database or clock access so the
 * explanation and edge cases can be unit-tested in isolation.
 */
public final class RecommendationCalculator {

    private static final BigDecimal FIFTY = BigDecimal.valueOf(50).setScale(2, RoundingMode.HALF_UP);
    private static final BigDecimal TWENTY = BigDecimal.valueOf(20).setScale(2, RoundingMode.HALF_UP);
    private static final BigDecimal THIRTY = BigDecimal.valueOf(30).setScale(2, RoundingMode.HALF_UP);

    private RecommendationCalculator() {
    }

    public static Views.ScoreBreakdown calculate(
            List<String> studentInterests,
            long studentCampusId,
            List<Views.AvailabilityInput> availability,
            List<String> activityTags,
            long activityCampusId,
            LocalDateTime startAt,
            LocalDateTime endAt) {

        Set<String> tagSet = new LinkedHashSet<>(activityTags);
        LinkedHashSet<String> matched = new LinkedHashSet<>();
        for (String interest : studentInterests) {
            if (interest != null && tagSet.contains(interest)) {
                matched.add(interest);
            }
        }

        BigDecimal interestScore;
        String interestText;
        if (tagSet.isEmpty()) {
            interestScore = zero();
            interestText = "兴趣：活动未设置标签，计0分";
        } else if (matched.isEmpty()) {
            interestScore = zero();
            interestText = "兴趣：未命中活动标签，计0分";
        } else {
            interestScore = FIFTY.multiply(BigDecimal.valueOf(matched.size()))
                    .divide(BigDecimal.valueOf(tagSet.size()), 2, RoundingMode.HALF_UP);
            interestText = "兴趣：命中「" + String.join("、", tagSet) + "」中的「"
                    + String.join("、", matched) + "」，" + matched.size() + "/" + tagSet.size()
                    + "，得" + plain(interestScore) + "分";
        }

        BigDecimal campusScore;
        String campusText;
        if (studentCampusId == activityCampusId) {
            campusScore = TWENTY;
            campusText = "校区：同校区，得20分";
        } else {
            campusScore = zero();
            campusText = "校区：跨校区，得0分";
        }

        long activityMinutes = Duration.between(startAt, endAt).toMinutes();
        long coveredMinutes = overlapMinutes(availability, startAt, endAt);
        if (activityMinutes <= 0) {
            activityMinutes = 1;
        }
        coveredMinutes = Math.min(Math.max(coveredMinutes, 0), activityMinutes);
        BigDecimal timeScore = THIRTY.multiply(BigDecimal.valueOf(coveredMinutes))
                .divide(BigDecimal.valueOf(activityMinutes), 2, RoundingMode.HALF_UP);
        String timeText;
        if (coveredMinutes == 0) {
            timeText = "空闲：活动时间与空闲时段无重叠，得0分";
        } else if (coveredMinutes == activityMinutes) {
            timeText = "空闲：覆盖全程" + activityMinutes + "分钟，得30分";
        } else {
            timeText = "空闲：覆盖" + coveredMinutes + "/" + activityMinutes + "分钟，得"
                    + plain(timeScore) + "分";
        }

        BigDecimal total = interestScore.add(campusScore).add(timeScore).setScale(2, RoundingMode.HALF_UP);
        return new Views.ScoreBreakdown(interestScore, campusScore, timeScore, total,
                List.of(interestText, campusText, timeText));
    }

    private static long overlapMinutes(List<Views.AvailabilityInput> availability,
                                       LocalDateTime startAt, LocalDateTime endAt) {
        if (availability == null || availability.isEmpty()) {
            return 0;
        }
        List<Views.AvailabilityInput> valid = new ArrayList<>();
        for (Views.AvailabilityInput slot : availability) {
            if (slot != null && slot.startAt() != null && slot.endAt() != null
                    && slot.startAt().isBefore(slot.endAt())) {
                valid.add(slot);
            }
        }
        if (valid.isEmpty()) {
            return 0;
        }
        valid.sort(Comparator.comparing(Views.AvailabilityInput::startAt));

        List<Views.AvailabilityInput> merged = new ArrayList<>();
        LocalDateTime curStart = valid.get(0).startAt();
        LocalDateTime curEnd = valid.get(0).endAt();
        for (int i = 1; i < valid.size(); i++) {
            Views.AvailabilityInput next = valid.get(i);
            if (!next.startAt().isAfter(curEnd)) {
                if (next.endAt().isAfter(curEnd)) {
                    curEnd = next.endAt();
                }
            } else {
                merged.add(new Views.AvailabilityInput(curStart, curEnd));
                curStart = next.startAt();
                curEnd = next.endAt();
            }
        }
        merged.add(new Views.AvailabilityInput(curStart, curEnd));

        long covered = 0;
        for (Views.AvailabilityInput slot : merged) {
            LocalDateTime from = slot.startAt().isAfter(startAt) ? slot.startAt() : startAt;
            LocalDateTime to = slot.endAt().isBefore(endAt) ? slot.endAt() : endAt;
            if (from.isBefore(to)) {
                covered += Duration.between(from, to).toMinutes();
            }
        }
        return covered;
    }

    private static BigDecimal zero() {
        return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
    }

    private static String plain(BigDecimal value) {
        BigDecimal stripped = value.stripTrailingZeros();
        return stripped.scale() < 0 ? stripped.setScale(0, RoundingMode.UNNECESSARY).toPlainString()
                : stripped.toPlainString();
    }
}
