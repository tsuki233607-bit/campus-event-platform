package com.campus.event.domain;

public final class Enums {

    private Enums() {
    }

    public enum Role {
        STUDENT, ORGANIZER, CAMPUS_ADMIN
    }

    public enum ActivityStatus {
        DRAFT, PENDING, APPROVED, REJECTED
    }

    public enum ParticipationStatus {
        CONFIRMED, WAITLISTED, CANCELLED, WITHDRAWN, SKIPPED
    }
}
