package com.campus.event.domain;

import java.time.LocalDateTime;

public record OperationLog(
        long id,
        String requestId,
        long activityId,
        long operatorUserId,
        long subjectStudentId,
        String action,
        String fromStatus,
        String toStatus,
        String reasonCode,
        String detail,
        LocalDateTime createdAt
) {
}
