package com.campus.event.repository;

import com.campus.event.dto.Views;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public class NotificationRepository {

    private static final RowMapper<Views.NotificationView> MAPPER = (rs, rowNum) -> new Views.NotificationView(
            rs.getLong("id"),
            rs.getString("type"),
            rs.getString("title"),
            rs.getString("body"),
            rs.getObject("activity_id") == null ? null : rs.getLong("activity_id"),
            rs.getTimestamp("read_at") != null,
            rs.getTimestamp("created_at").toLocalDateTime(),
            rs.getTimestamp("read_at") == null ? null : rs.getTimestamp("read_at").toLocalDateTime()
    );

    private static final String SELECT = """
            SELECT id, type, title, body, activity_id, read_at, created_at
            FROM notification
            """;

    private final JdbcTemplate jdbc;

    public NotificationRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void insert(long userId, String type, String title, String body, Long activityId,
                       String dedupeKey, LocalDateTime now) {
        jdbc.update("""
                INSERT INTO notification (user_id, type, title, body, activity_id, dedupe_key, read_at, created_at)
                VALUES (?, ?, ?, ?, ?, ?, NULL, ?)
                """, userId, type, title, body, activityId, dedupeKey, now);
    }

    /** Used by scheduled reminders so a repeated scan cannot duplicate the same reminder. */
    public void insertIgnore(long userId, String type, String title, String body, Long activityId,
                             String dedupeKey, LocalDateTime now) {
        jdbc.update("""
                INSERT IGNORE INTO notification (user_id, type, title, body, activity_id, dedupe_key, read_at, created_at)
                VALUES (?, ?, ?, ?, ?, ?, NULL, ?)
                """, userId, type, title, body, activityId, dedupeKey, now);
    }

    public List<Views.NotificationView> findPage(long userId, boolean unreadOnly, int limit, int offset) {
        StringBuilder sql = new StringBuilder(SELECT + " WHERE user_id = ?");
        if (unreadOnly) {
            sql.append(" AND read_at IS NULL");
        }
        sql.append(" ORDER BY created_at DESC, id DESC LIMIT ? OFFSET ?");
        return jdbc.query(sql.toString(), MAPPER, userId, limit, offset);
    }

    public long count(long userId, boolean unreadOnly) {
        String sql = "SELECT COUNT(*) FROM notification WHERE user_id = ?" + (unreadOnly ? " AND read_at IS NULL" : "");
        Long count = jdbc.queryForObject(sql, Long.class, userId);
        return count == null ? 0 : count;
    }

    public long unreadCount(long userId) {
        Long count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM notification WHERE user_id = ? AND read_at IS NULL", Long.class, userId);
        return count == null ? 0 : count;
    }

    public int markRead(long userId, long notificationId, LocalDateTime now) {
        return jdbc.update("""
                UPDATE notification SET read_at = ?
                WHERE id = ? AND user_id = ? AND read_at IS NULL
                """, now, notificationId, userId);
    }

    public int markAllRead(long userId, LocalDateTime now) {
        return jdbc.update("""
                UPDATE notification SET read_at = ?
                WHERE user_id = ? AND read_at IS NULL
                """, now, userId);
    }

    public boolean existsForUser(long userId, long notificationId) {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM notification WHERE id = ? AND user_id = ?", Integer.class,
                notificationId, userId);
        return count != null && count > 0;
    }
}
