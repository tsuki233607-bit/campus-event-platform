package com.campus.event.domain;

import com.campus.event.domain.Enums.ParticipationStatus;

import java.time.LocalDateTime;

public record Participation(
        long id,
        long activityId,
        long studentId,
        ParticipationStatus status,
        Long queueTicket,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
}
