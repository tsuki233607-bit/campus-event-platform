package com.campus.event.dto;

import com.campus.event.domain.Campus;
import com.campus.event.domain.Enums.ActivityStatus;
import com.campus.event.domain.Enums.ParticipationStatus;
import com.campus.event.domain.Enums.Role;
import com.campus.event.domain.OperationLog;
import com.campus.event.domain.Tag;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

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
            String location,
            String contact,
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
            String location,
            String contact,
            LocalDateTime startAt,
            LocalDateTime endAt,
            LocalDateTime regStartAt,
            LocalDateTime regEndAt,
            int capacity,
            int gradeMin,
            int gradeMax,
            ActivityStatus status,
            String phase,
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

    public record ActivityPage(
            List<ActivityView> items,
            long total,
            int page,
            int size,
            Map<String, Long> statusCounts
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
            String location,
            String contact,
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

    public record RecommendationPage(
            List<RecommendationView> items,
            long total,
            int page,
            int size,
            long allCount,
            long availableCount,
            long mineCount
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
            String location,
            String contact,
            LocalDateTime startAt,
            LocalDateTime endAt,
            LocalDateTime regStartAt,
            LocalDateTime regEndAt,
            int capacity,
            String phase,
            ParticipationStatus status,
            Long queueTicket,
            LocalDateTime updatedAt,
            String latestReasonCode,
            String latestReasonDetail,
            boolean cancellable,
            boolean withdrawable
    ) {
    }

    public record NotificationView(
            long id,
            String type,
            String title,
            String body,
            Long activityId,
            boolean read,
            LocalDateTime createdAt,
            LocalDateTime readAt
    ) {
    }

    public record NotificationPage(
            List<NotificationView> items,
            long total,
            int page,
            int size,
            long unreadCount
    ) {
    }

    public record ParticipationPage(
            List<ParticipationView> items,
            long total,
            int page,
            int size,
            Map<String, Long> counts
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
            String phase,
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
            List<ActivityStatRow> activities,
            LocalDate from,
            LocalDate to
    ) {
    }

    public record ReferenceData(List<Campus> campuses, List<Tag> tags, List<Integer> grades) {
    }
}
