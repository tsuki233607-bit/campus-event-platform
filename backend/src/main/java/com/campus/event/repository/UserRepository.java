package com.campus.event.repository;

import com.campus.event.domain.AppUser;
import com.campus.event.domain.Enums.Role;
import com.campus.event.domain.Tag;
import com.campus.event.dto.Views;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Repository
public class UserRepository {

    private static final String SELECT_USER = """
            SELECT u.id, u.username, u.password_hash, u.role, u.campus_id, u.grade, u.enabled,
                   c.name AS campus_name
            FROM app_user u
            JOIN campus c ON c.id = u.campus_id
            """;

    private static final RowMapper<AppUser> USER_MAPPER = (rs, rowNum) -> new AppUser(
            rs.getLong("id"),
            rs.getString("username"),
            rs.getString("password_hash"),
            Role.valueOf(rs.getString("role")),
            rs.getLong("campus_id"),
            rs.getObject("grade") == null ? null : rs.getInt("grade"),
            rs.getBoolean("enabled"),
            rs.getString("campus_name")
    );

    private final JdbcTemplate jdbc;

    public UserRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<AppUser> findByUsername(String username) {
        return jdbc.query(SELECT_USER + " WHERE u.username = ?", USER_MAPPER, username).stream().findFirst();
    }

    public Optional<AppUser> findById(long id) {
        return jdbc.query(SELECT_USER + " WHERE u.id = ?", USER_MAPPER, id).stream().findFirst();
    }

    /**
     * Locks only the user row. A scalar subquery supplies the display name without
     * adding another table to the locking read.
     */
    public Optional<AppUser> findByIdForUpdate(long id) {
        String sql = """
                SELECT u.id, u.username, u.password_hash, u.role, u.campus_id, u.grade, u.enabled,
                       (SELECT c.name FROM campus c WHERE c.id = u.campus_id) AS campus_name
                FROM app_user u
                WHERE u.id = ?
                FOR UPDATE
                """;
        return jdbc.query(sql, USER_MAPPER, id).stream().findFirst();
    }

    public List<Tag> findInterestTags(long studentId) {
        return jdbc.query("""
                SELECT t.id, t.name
                FROM student_interest si
                JOIN interest_tag t ON t.id = si.tag_id
                WHERE si.student_id = ?
                ORDER BY t.id
                """, (rs, rowNum) -> new Tag(rs.getLong("id"), rs.getString("name")), studentId);
    }

    public List<Long> findInterestTagIds(long studentId) {
        return jdbc.queryForList("SELECT tag_id FROM student_interest WHERE student_id = ? ORDER BY tag_id",
                Long.class, studentId);
    }

    public List<Views.AvailabilitySlot> findAvailabilities(long studentId) {
        return jdbc.query("""
                SELECT id, start_at, end_at
                FROM availability
                WHERE student_id = ?
                ORDER BY start_at, id
                """, (rs, rowNum) -> new Views.AvailabilitySlot(
                rs.getLong("id"),
                rs.getTimestamp("start_at").toLocalDateTime(),
                rs.getTimestamp("end_at").toLocalDateTime()
        ), studentId);
    }

    public void replacePreferences(long studentId, List<Long> tagIds, List<Views.AvailabilityInput> slots) {
        jdbc.update("DELETE FROM student_interest WHERE student_id = ?", studentId);
        if (!tagIds.isEmpty()) {
            List<Object[]> tagArgs = new ArrayList<>();
            for (Long tagId : tagIds) {
                tagArgs.add(new Object[]{studentId, tagId});
            }
            jdbc.batchUpdate("INSERT INTO student_interest (student_id, tag_id) VALUES (?, ?)", tagArgs);
        }
        jdbc.update("DELETE FROM availability WHERE student_id = ?", studentId);
        if (!slots.isEmpty()) {
            List<Object[]> slotArgs = new ArrayList<>();
            for (Views.AvailabilityInput slot : slots) {
                slotArgs.add(new Object[]{studentId, slot.startAt(), slot.endAt()});
            }
            jdbc.batchUpdate("INSERT INTO availability (student_id, start_at, end_at) VALUES (?, ?, ?)", slotArgs);
        }
    }
}
