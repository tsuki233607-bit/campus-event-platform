package com.campus.event.domain;

import java.time.LocalDateTime;

public record ConflictInfo(long activityId, String title, LocalDateTime startAt, LocalDateTime endAt) {
}
