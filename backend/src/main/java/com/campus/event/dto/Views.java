package com.campus.event.dto;

import com.campus.event.domain.Campus;
import com.campus.event.domain.Enums.ActivityStatus;
import com.campus.event.domain.Enums.ParticipationStatus;
import com.campus.event.domain.Enums.Role;
import com.campus.event.domain.OperationLog;
import com.campus.event.domain.Tag;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public final class Views {

    private Views() {
    }

    public record AuthView(long id, String username, Role role, long campusId, String campusName, Integer grade) {
    }

    public record ManagedUserView(
            long id,
            String username,
            Role role,
            long campusId,
            String campusName,
            Integer grade,
            boolean enabled,
            LocalDateTime createdAt
    ) {
    }

    public record AvailabilityInput(LocalDateTime startAt, LocalDateTime endAt) {
    }

    public record AvailabilitySlot(Long id, LocalDateTime startAt, LocalDateTime endAt) {
    }

    public record PreferenceView(List<Tag> interests, List<AvailabilitySlot> availabilities) {
    }

    public record PreferenceUpdateRequest(List<Long> interestTagIds, List<AvailabilityInput> availabilities) {
    }

    public record ActivityRequest(
            String title,
            String description,
            Long campusId,
            LocalDateTime startAt,
            LocalDateTime endAt,
            LocalDateTime regStartAt,
            LocalDateTime regEndAt,
            Integer capacity,
            Integer gradeMin,
            Integer gradeMax,
            List<Long> tagIds,
            List<Long> allowedCampusIds
    ) {
    }

    public record RejectRequest(String reason) {
    }

    public record ReviewItem(long id, String actorName, String action, String reason, LocalDateTime createdAt) {
    }

    public record ActivityView(
            long id,
            long organizerId,
            String organizerName,
            long campusId,
            String campusName,
            String title,
            String description,
            LocalDateTime startAt,
            LocalDateTime endAt,
            LocalDateTime regStartAt,
            LocalDateTime regEndAt,
            int capacity,
            int gradeMin,
            int gradeMax,
            ActivityStatus status,
            String rejectReason,
            LocalDateTime reviewedAt,
            LocalDateTime createdAt,
            List<Tag> tags,
            List<Campus> allowedCampuses,
            int confirmedCount,
            int waitlistedCount,
            int remaining,
            List<ReviewItem> reviews
    ) {
    }

    public record ScoreBreakdown(
            BigDecimal interestScore,
            BigDecimal campusScore,
            BigDecimal timeScore,
            BigDecimal totalScore,
            List<String> details
    ) {
    }

    public record RecommendationView(
            long id,
            String title,
            String description,
            long campusId,
            String campusName,
            String organizerName,
            LocalDateTime startAt,
            LocalDateTime endAt,
            LocalDateTime regStartAt,
            LocalDateTime regEndAt,
            int capacity,
            int confirmedCount,
            int waitlistedCount,
            int remaining,
            List<Tag> tags,
            List<Campus> allowedCampuses,
            int gradeMin,
            int gradeMax,
            BigDecimal interestScore,
            BigDecimal campusScore,
            BigDecimal timeScore,
            BigDecimal totalScore,
            String reason,
            List<String> scoreDetails,
            String actionState,
            List<String> blockingReasons,
            ParticipationStatus myStatus,
            Long myQueueTicket,
            boolean eligible,
            boolean timeConflict,
            boolean full,
            boolean registrationOpen
    ) {
    }

    public record EnrollmentResult(
            String code,
            String message,
            long activityId,
            ParticipationStatus status,
            Long queueTicket,
            LocalDateTime changedAt
    ) {
    }

    public record ParticipationView(
            long id,
            long activityId,
            String title,
            String campusName,
            String organizerName,
            LocalDateTime startAt,
            LocalDateTime endAt,
            LocalDateTime regStartAt,
            LocalDateTime regEndAt,
            int capacity,
            ParticipationStatus status,
            Long queueTicket,
            LocalDateTime updatedAt,
            String latestReasonCode,
            String latestReasonDetail,
            boolean cancellable,
            boolean withdrawable
    ) {
    }

    public record ParticipantView(
            long studentId,
            String username,
            String campusName,
            Integer grade,
            ParticipationStatus status,
            Long queueTicket,
            LocalDateTime updatedAt,
            String latestReasonCode,
            String latestReasonDetail
    ) {
    }

    public record ParticipantsView(ActivityView activity, List<ParticipantView> participants,
                                   List<OperationLog> logs) {
    }

    public record ActivityStatRow(
            long activityId,
            String title,
            LocalDateTime startAt,
            int capacity,
            int confirmed,
            int waitlisted,
            int cancelled,
            int withdrawn,
            int skipped,
            int remaining,
            BigDecimal usageRate
    ) {
    }

    public record CampusStatistics(
            long campusId,
            String campusName,
            int approvedActivityCount,
            int pendingActivityCount,
            int capacityTotal,
            int confirmedTotal,
            int waitlistedTotal,
            int cancelledTotal,
            int withdrawnTotal,
            int skippedTotal,
            BigDecimal usageRate,
            List<ActivityStatRow> activities
    ) {
    }

    public record ReferenceData(List<Campus> campuses, List<Tag> tags, List<Integer> grades) {
    }
}
