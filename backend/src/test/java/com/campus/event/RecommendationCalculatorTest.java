package com.campus.event;

import com.campus.event.dto.Views;
import com.campus.event.service.RecommendationCalculator;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RecommendationCalculatorTest {

    private static final LocalDateTime START = LocalDateTime.of(2026, 12, 29, 10, 0);
    private static final LocalDateTime END = START.plusHours(1);

    @Test
    void reproducesTheDocumentedSixtySevenPointFiveExample() {
        Views.ScoreBreakdown score = RecommendationCalculator.calculate(
                List.of("编程"),
                1L,
                List.of(slot(START.minusMinutes(30), START.plusMinutes(45))),
                List.of("编程", "人工智能"),
                1L,
                START, END);

        assertEquals(new BigDecimal("25.00"), score.interestScore());
        assertEquals(new BigDecimal("20.00"), score.campusScore());
        assertEquals(new BigDecimal("22.50"), score.timeScore());
        assertEquals(new BigDecimal("67.50"), score.totalScore());
        assertTrue(score.details().stream().anyMatch(text -> text.contains("1/2")));
        assertTrue(score.details().stream().anyMatch(text -> text.contains("45/60")));
    }

    @Test
    void overlappingAvailabilityIsUnitedBeforeOverlapIsMeasured() {
        // Union is 09:30–10:45, so the 10:00–11:00 activity is covered 45 minutes.
        // Naively adding both slots would wrongly count 60 minutes and award 30 points.
        Views.ScoreBreakdown score = RecommendationCalculator.calculate(
                List.of("编程"), 1L,
                List.of(slot(START.minusMinutes(30), START.plusMinutes(30)),
                        slot(START.plusMinutes(15), START.plusMinutes(45))),
                List.of("编程"), 1L, START, END);

        assertEquals(new BigDecimal("22.50"), score.timeScore());
        assertEquals(new BigDecimal("92.50"), score.totalScore());
    }

    @Test
    void adjacentOrOutOfBoundsAvailabilityCannotExceedFullTimeScore() {
        Views.ScoreBreakdown score = RecommendationCalculator.calculate(
                List.of(), 1L,
                List.of(slot(START.minusHours(2), START.plusMinutes(20)),
                        slot(START.plusMinutes(20), START.plusHours(3))),
                List.of("音乐"), 2L, START, END);

        assertEquals(new BigDecimal("0.00"), score.interestScore());
        assertEquals(new BigDecimal("0.00"), score.campusScore());
        assertEquals(new BigDecimal("30.00"), score.timeScore());
        assertEquals(new BigDecimal("30.00"), score.totalScore());
    }

    @Test
    void noTagsOrNoCommonInterestsScoreZeroForInterest() {
        Views.ScoreBreakdown noTags = RecommendationCalculator.calculate(
                List.of("编程"), 1L, List.of(), List.of(), 1L, START, END);
        assertEquals(new BigDecimal("0.00"), noTags.interestScore());
        assertEquals(new BigDecimal("20.00"), noTags.campusScore());
        assertEquals(new BigDecimal("0.00"), noTags.timeScore());

        Views.ScoreBreakdown noMatch = RecommendationCalculator.calculate(
                List.of("音乐"), 1L, List.of(), List.of("编程", "人工智能"), 1L, START, END);
        assertEquals(new BigDecimal("0.00"), noMatch.interestScore());
    }

    @Test
    void fractionalInterestScoreIsRoundedToTwoDecimals() {
        Views.ScoreBreakdown score = RecommendationCalculator.calculate(
                List.of("编程"), 1L, List.of(), List.of("编程", "人工智能", "学术"), 1L, START, END);
        assertEquals(new BigDecimal("16.67"), score.interestScore());
        assertEquals(new BigDecimal("36.67"), score.totalScore());
    }

    private static Views.AvailabilityInput slot(LocalDateTime start, LocalDateTime end) {
        return new Views.AvailabilityInput(start, end);
    }
}
