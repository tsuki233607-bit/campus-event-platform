package com.campus.event.domain;

import com.campus.event.domain.Enums.Role;

public record AppUser(long id, String username, String passwordHash, Role role, long campusId,
                      Integer grade, boolean enabled, String campusName) {
}
