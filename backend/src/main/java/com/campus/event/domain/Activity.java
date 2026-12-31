package com.campus.event.domain;

import com.campus.event.domain.Enums.ActivityStatus;

import java.time.LocalDateTime;

public record Activity(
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
        String rejectReason,
        Long reviewedBy,
        LocalDateTime reviewedAt,
        LocalDateTime createdAt
) {
}
