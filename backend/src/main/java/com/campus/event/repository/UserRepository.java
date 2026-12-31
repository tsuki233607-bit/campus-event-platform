package com.campus.event.repository;

import com.campus.event.domain.AppUser;
import com.campus.event.domain.Enums.Role;
import com.campus.event.domain.Tag;
import com.campus.event.dto.Views;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import java.sql.PreparedStatement;
import java.sql.Statement;
import java.time.LocalDateTime;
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

    private static final RowMapper<Views.ManagedUserView> MANAGED_USER_MAPPER = (rs, rowNum) -> new Views.ManagedUserView(
            rs.getLong("id"),
            rs.getString("username"),
            Role.valueOf(rs.getString("role")),
            rs.getLong("campus_id"),
            rs.getString("campus_name"),
            rs.getObject("grade") == null ? null : rs.getInt("grade"),
            rs.getBoolean("enabled"),
            rs.getTimestamp("created_at").toLocalDateTime()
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

    public List<Views.ManagedUserView> findManagedByCampus(long campusId, String keyword, Role role,
                                                           Boolean enabled) {
        StringBuilder sql = new StringBuilder("""
                SELECT u.id, u.username, u.role, u.campus_id, c.name AS campus_name,
                       u.grade, u.enabled, u.created_at
                FROM app_user u
                JOIN campus c ON c.id = u.campus_id
                WHERE u.campus_id = ? AND u.role IN ('STUDENT', 'ORGANIZER')
                """);
        List<Object> args = new ArrayList<>();
        args.add(campusId);
        if (role != null) {
            sql.append(" AND u.role = ?");
            args.add(role.name());
        }
        if (enabled != null) {
            sql.append(" AND u.enabled = ?");
            args.add(enabled);
        }
        if (keyword != null && !keyword.isBlank()) {
            sql.append(" AND LOCATE(?, u.username) > 0");
            args.add(keyword.trim());
        }
        sql.append(" ORDER BY FIELD(u.role, 'STUDENT', 'ORGANIZER'), u.enabled DESC, u.username, u.id");
        return jdbc.query(sql.toString(), MANAGED_USER_MAPPER, args.toArray());
    }

    public Optional<Views.ManagedUserView> findManagedById(long id) {
        return jdbc.query("""
                SELECT u.id, u.username, u.role, u.campus_id, c.name AS campus_name,
                       u.grade, u.enabled, u.created_at
                FROM app_user u
                JOIN campus c ON c.id = u.campus_id
                WHERE u.id = ?
                """, MANAGED_USER_MAPPER, id).stream().findFirst();
    }

    public boolean usernameExists(String username, Long excludeId) {
        Integer count;
        if (excludeId == null) {
            count = jdbc.queryForObject("SELECT COUNT(*) FROM app_user WHERE username = ?", Integer.class, username);
        } else {
            count = jdbc.queryForObject("SELECT COUNT(*) FROM app_user WHERE username = ? AND id <> ?",
                    Integer.class, username, excludeId);
        }
        return count != null && count > 0;
    }

    public long insertUser(String username, String passwordHash, Role role, long campusId, Integer grade,
                           LocalDateTime now) {
        String sql = """
                INSERT INTO app_user (username, password_hash, role, campus_id, grade, enabled, created_at)
                VALUES (?, ?, ?, ?, ?, 1, ?)
                """;
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement ps = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
            ps.setString(1, username);
            ps.setString(2, passwordHash);
            ps.setString(3, role.name());
            ps.setLong(4, campusId);
            ps.setObject(5, grade);
            ps.setObject(6, now);
            return ps;
        }, keyHolder);
        return keyHolder.getKey().longValue();
    }

    public void updateAccount(long id, String username, Integer grade, boolean enabled) {
        jdbc.update("UPDATE app_user SET username = ?, grade = ?, enabled = ? WHERE id = ?",
                username, grade, enabled, id);
    }

    public void updatePasswordHash(long id, String passwordHash) {
        jdbc.update("UPDATE app_user SET password_hash = ? WHERE id = ?", passwordHash, id);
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
