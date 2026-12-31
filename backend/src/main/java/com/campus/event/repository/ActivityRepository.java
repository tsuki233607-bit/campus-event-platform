package com.campus.event.repository;

import com.campus.event.domain.Activity;
import com.campus.event.domain.Campus;
import com.campus.event.domain.Enums.ActivityStatus;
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
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Repository
public class ActivityRepository {

    private static final String SELECT_ACTIVITY = """
            SELECT a.id, a.organizer_id, o.username AS organizer_name, a.campus_id, c.name AS campus_name,
                   a.title, a.description, a.location, a.contact, a.start_at, a.end_at,
                   a.reg_start_at, a.reg_end_at,
                   a.capacity, a.grade_min, a.grade_max, a.status, a.reject_reason, a.reviewed_by,
                   a.reviewed_at, a.created_at
            FROM activity a
            JOIN app_user o ON o.id = a.organizer_id
            JOIN campus c ON c.id = a.campus_id
            """;

    private static final RowMapper<Activity> ACTIVITY_MAPPER = (rs, rowNum) -> new Activity(
            rs.getLong("id"),
            rs.getLong("organizer_id"),
            rs.getString("organizer_name"),
            rs.getLong("campus_id"),
            rs.getString("campus_name"),
            rs.getString("title"),
            rs.getString("description"),
            rs.getString("location"),
            rs.getString("contact"),
            rs.getTimestamp("start_at").toLocalDateTime(),
            rs.getTimestamp("end_at").toLocalDateTime(),
            rs.getTimestamp("reg_start_at").toLocalDateTime(),
            rs.getTimestamp("reg_end_at").toLocalDateTime(),
            rs.getInt("capacity"),
            rs.getInt("grade_min"),
            rs.getInt("grade_max"),
            ActivityStatus.valueOf(rs.getString("status")),
            rs.getString("reject_reason"),
            rs.getObject("reviewed_by") == null ? null : rs.getLong("reviewed_by"),
            rs.getTimestamp("reviewed_at") == null ? null : rs.getTimestamp("reviewed_at").toLocalDateTime(),
            rs.getTimestamp("created_at").toLocalDateTime()
    );

    private final JdbcTemplate jdbc;

    public ActivityRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<Activity> findById(long id) {
        return jdbc.query(SELECT_ACTIVITY + " WHERE a.id = ?", ACTIVITY_MAPPER, id).stream().findFirst();
    }

    public Optional<Activity> findByIdForUpdate(long id) {
        List<Long> locked = jdbc.queryForList("SELECT id FROM activity WHERE id = ? FOR UPDATE", Long.class, id);
        if (locked.isEmpty()) {
            return Optional.empty();
        }
        return findById(id);
    }

    public List<Activity> findByOrganizer(long organizerId) {
        return jdbc.query(SELECT_ACTIVITY + " WHERE a.organizer_id = ? ORDER BY a.created_at DESC, a.id DESC",
                ACTIVITY_MAPPER, organizerId);
    }

    public List<Activity> searchByOrganizer(long organizerId, String keyword, ActivityStatus status,
                                            int limit, int offset) {
        StringBuilder sql = new StringBuilder(SELECT_ACTIVITY + " WHERE a.organizer_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(organizerId);
        appendKeywordAndStatus(sql, args, keyword, status);
        sql.append(" ORDER BY a.created_at DESC, a.id DESC LIMIT ? OFFSET ?");
        args.add(limit);
        args.add(offset);
        return jdbc.query(sql.toString(), ACTIVITY_MAPPER, args.toArray());
    }

    public long countByOrganizer(long organizerId, String keyword, ActivityStatus status) {
        StringBuilder sql = new StringBuilder("SELECT COUNT(*) FROM activity a WHERE a.organizer_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(organizerId);
        appendKeywordAndStatus(sql, args, keyword, status);
        Long count = jdbc.queryForObject(sql.toString(), Long.class, args.toArray());
        return count == null ? 0 : count;
    }

    public Map<String, Long> countByOrganizerGrouped(long organizerId, String keyword) {
        StringBuilder sql = new StringBuilder(
                "SELECT a.status AS status, COUNT(*) AS cnt FROM activity a WHERE a.organizer_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(organizerId);
        appendKeywordOnly(sql, args, keyword);
        sql.append(" GROUP BY a.status");
        Map<String, Long> result = new java.util.LinkedHashMap<>();
        jdbc.query(sql.toString(), args.toArray(), rs -> {
            result.put(rs.getString("status"), rs.getLong("cnt"));
        });
        return result;
    }

    public List<Activity> findByCampus(long campusId, ActivityStatus status) {
        if (status == null) {
            return jdbc.query(SELECT_ACTIVITY + """
                     WHERE a.campus_id = ?
                    ORDER BY CASE a.status WHEN 'PENDING' THEN 0 ELSE 1 END, a.created_at DESC, a.id DESC
                    """, ACTIVITY_MAPPER, campusId);
        }
        return jdbc.query(SELECT_ACTIVITY + """
                 WHERE a.campus_id = ? AND a.status = ?
                ORDER BY a.start_at, a.id
                """, ACTIVITY_MAPPER, campusId, status.name());
    }

    public List<Activity> searchByCampus(long campusId, String keyword, ActivityStatus status,
                                         int limit, int offset) {
        StringBuilder sql = new StringBuilder(SELECT_ACTIVITY + " WHERE a.campus_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(campusId);
        appendKeywordAndStatus(sql, args, keyword, status);
        sql.append(" ORDER BY CASE a.status WHEN 'PENDING' THEN 0 ELSE 1 END, a.created_at DESC, a.id DESC");
        sql.append(" LIMIT ? OFFSET ?");
        args.add(limit);
        args.add(offset);
        return jdbc.query(sql.toString(), ACTIVITY_MAPPER, args.toArray());
    }

    public long countByCampus(long campusId, String keyword, ActivityStatus status) {
        StringBuilder sql = new StringBuilder("SELECT COUNT(*) FROM activity a WHERE a.campus_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(campusId);
        appendKeywordAndStatus(sql, args, keyword, status);
        Long count = jdbc.queryForObject(sql.toString(), Long.class, args.toArray());
        return count == null ? 0 : count;
    }

    public Map<String, Long> countByCampusGrouped(long campusId, String keyword) {
        StringBuilder sql = new StringBuilder(
                "SELECT a.status AS status, COUNT(*) AS cnt FROM activity a WHERE a.campus_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(campusId);
        appendKeywordOnly(sql, args, keyword);
        sql.append(" GROUP BY a.status");
        Map<String, Long> result = new java.util.LinkedHashMap<>();
        jdbc.query(sql.toString(), args.toArray(), rs -> {
            result.put(rs.getString("status"), rs.getLong("cnt"));
        });
        return result;
    }

    public List<Activity> findApprovedUpcoming(LocalDateTime now) {
        return jdbc.query(SELECT_ACTIVITY + """
                 WHERE a.status = 'APPROVED' AND a.start_at > ?
                ORDER BY a.start_at, a.id
                """, ACTIVITY_MAPPER, now);
    }

    public long insert(Activity a) {
        String sql = """
                INSERT INTO activity (organizer_id, campus_id, title, description, start_at, end_at,
                    reg_start_at, reg_end_at, capacity, grade_min, grade_max, status, reject_reason,
                    reviewed_by, reviewed_at, created_at, updated_at, location, contact)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """;
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement ps = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
            ps.setLong(1, a.organizerId());
            ps.setLong(2, a.campusId());
            ps.setString(3, a.title());
            ps.setString(4, a.description());
            ps.setObject(5, a.startAt());
            ps.setObject(6, a.endAt());
            ps.setObject(7, a.regStartAt());
            ps.setObject(8, a.regEndAt());
            ps.setInt(9, a.capacity());
            ps.setInt(10, a.gradeMin());
            ps.setInt(11, a.gradeMax());
            ps.setString(12, a.status().name());
            ps.setString(13, a.rejectReason());
            if (a.reviewedBy() == null) {
                ps.setObject(14, null);
            } else {
                ps.setLong(14, a.reviewedBy());
            }
            ps.setObject(15, a.reviewedAt());
            ps.setObject(16, a.createdAt());
            ps.setObject(17, a.createdAt());
            ps.setString(18, a.location());
            ps.setString(19, a.contact());
            return ps;
        }, keyHolder);
        return keyHolder.getKey().longValue();
    }

    public void updateEditable(Activity a, LocalDateTime now) {
        jdbc.update("""
                UPDATE activity
                SET title = ?, description = ?, start_at = ?, end_at = ?, reg_start_at = ?, reg_end_at = ?,
                    capacity = ?, grade_min = ?, grade_max = ?, status = 'DRAFT', reject_reason = NULL,
                    reviewed_by = NULL, reviewed_at = NULL, updated_at = ?, location = ?, contact = ?
                WHERE id = ?
                """, a.title(), a.description(), a.startAt(), a.endAt(), a.regStartAt(), a.regEndAt(),
                a.capacity(), a.gradeMin(), a.gradeMax(), now, a.location(), a.contact(), a.id());
    }

    public void updateStatus(long id, ActivityStatus status, String rejectReason, Long reviewerId,
                             LocalDateTime reviewedAt, LocalDateTime now) {
        jdbc.update("""
                UPDATE activity
                SET status = ?, reject_reason = ?, reviewed_by = ?, reviewed_at = ?, updated_at = ?
                WHERE id = ?
                """, status.name(), rejectReason, reviewerId, reviewedAt, now, id);
    }

    public void replaceTags(long activityId, Collection<Long> tagIds) {
        jdbc.update("DELETE FROM activity_tag WHERE activity_id = ?", activityId);
        for (Long tagId : tagIds) {
            jdbc.update("INSERT INTO activity_tag (activity_id, tag_id) VALUES (?, ?)", activityId, tagId);
        }
    }

    public void replaceAllowedCampuses(long activityId, Collection<Long> campusIds) {
        jdbc.update("DELETE FROM activity_allowed_campus WHERE activity_id = ?", activityId);
        for (Long campusId : campusIds) {
            jdbc.update("INSERT INTO activity_allowed_campus (activity_id, campus_id) VALUES (?, ?)",
                    activityId, campusId);
        }
    }

    public List<Tag> findTags(long activityId) {
        return jdbc.query("""
                SELECT t.id, t.name
                FROM activity_tag at
                JOIN interest_tag t ON t.id = at.tag_id
                WHERE at.activity_id = ?
                ORDER BY t.id
                """, (rs, rowNum) -> new Tag(rs.getLong("id"), rs.getString("name")), activityId);
    }

    public List<Campus> findAllowedCampuses(long activityId) {
        return jdbc.query("""
                SELECT c.id, c.code, c.name
                FROM activity_allowed_campus ac
                JOIN campus c ON c.id = ac.campus_id
                WHERE ac.activity_id = ?
                ORDER BY c.id
                """, (rs, rowNum) -> new Campus(rs.getLong("id"), rs.getString("code"), rs.getString("name")),
                activityId);
    }

    public void insertReview(long activityId, long actorId, String action, String reason, LocalDateTime now) {
        jdbc.update("""
                INSERT INTO activity_review (activity_id, actor_id, action, reason, created_at)
                VALUES (?, ?, ?, ?, ?)
                """, activityId, actorId, action, reason, now);
    }

    public List<Views.ReviewItem> findReviews(long activityId) {
        return jdbc.query("""
                SELECT r.id, u.username AS actor_name, r.action, r.reason, r.created_at
                FROM activity_review r
                JOIN app_user u ON u.id = r.actor_id
                WHERE r.activity_id = ?
                ORDER BY r.created_at, r.id
                """, (rs, rowNum) -> new Views.ReviewItem(
                rs.getLong("id"),
                rs.getString("actor_name"),
                rs.getString("action"),
                rs.getString("reason"),
                rs.getTimestamp("created_at").toLocalDateTime()
        ), activityId);
    }

    private static void appendKeywordAndStatus(StringBuilder sql, List<Object> args,
                                               String keyword, ActivityStatus status) {
        if (status != null) {
            sql.append(" AND a.status = ?");
            args.add(status.name());
        }
        appendKeywordOnly(sql, args, keyword);
    }

    private static void appendKeywordOnly(StringBuilder sql, List<Object> args, String keyword) {
        if (keyword == null || keyword.isBlank()) {
            return;
        }
        String kw = keyword.trim();
        sql.append(" AND (LOCATE(?, a.title) > 0 OR LOCATE(?, a.location) > 0 OR LOCATE(?, a.description) > 0)");
        args.add(kw);
        args.add(kw);
        args.add(kw);
    }
}
