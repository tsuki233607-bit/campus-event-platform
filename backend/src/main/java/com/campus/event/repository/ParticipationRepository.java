package com.campus.event.repository;

import com.campus.event.domain.ConflictInfo;
import com.campus.event.domain.Enums.ParticipationStatus;
import com.campus.event.domain.OperationLog;
import com.campus.event.domain.Participation;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import java.sql.PreparedStatement;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public class ParticipationRepository {

    private static final RowMapper<Participation> PARTICIPATION_MAPPER = (rs, rowNum) -> new Participation(
            rs.getLong("id"),
            rs.getLong("activity_id"),
            rs.getLong("student_id"),
            ParticipationStatus.valueOf(rs.getString("status")),
            rs.getObject("queue_ticket") == null ? null : rs.getLong("queue_ticket"),
            rs.getTimestamp("created_at").toLocalDateTime(),
            rs.getTimestamp("updated_at").toLocalDateTime()
    );

    private static final RowMapper<OperationLog> LOG_MAPPER = (rs, rowNum) -> new OperationLog(
            rs.getLong("id"),
            rs.getString("request_id"),
            rs.getLong("activity_id"),
            rs.getLong("operator_user_id"),
            rs.getLong("subject_student_id"),
            rs.getString("action"),
            rs.getString("from_status"),
            rs.getString("to_status"),
            rs.getString("reason_code"),
            rs.getString("detail"),
            rs.getTimestamp("created_at").toLocalDateTime()
    );

    private final JdbcTemplate jdbc;

    public ParticipationRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<Participation> find(long activityId, long studentId) {
        return jdbc.query("""
                SELECT id, activity_id, student_id, status, queue_ticket, created_at, updated_at
                FROM participation
                WHERE activity_id = ? AND student_id = ?
                """, PARTICIPATION_MAPPER, activityId, studentId).stream().findFirst();
    }

    public Optional<Participation> findForUpdate(long activityId, long studentId) {
        return jdbc.query("""
                SELECT id, activity_id, student_id, status, queue_ticket, created_at, updated_at
                FROM participation
                WHERE activity_id = ? AND student_id = ?
                FOR UPDATE
                """, PARTICIPATION_MAPPER, activityId, studentId).stream().findFirst();
    }

    public List<Participation> findByStudent(long studentId) {
        return jdbc.query("""
                SELECT id, activity_id, student_id, status, queue_ticket, created_at, updated_at
                FROM participation
                WHERE student_id = ?
                ORDER BY updated_at DESC, id DESC
                """, PARTICIPATION_MAPPER, studentId);
    }

    public List<Participation> findByActivity(long activityId) {
        return jdbc.query("""
                SELECT id, activity_id, student_id, status, queue_ticket, created_at, updated_at
                FROM participation
                WHERE activity_id = ?
                ORDER BY FIELD(status, 'CONFIRMED', 'WAITLISTED', 'SKIPPED', 'CANCELLED', 'WITHDRAWN'),
                         queue_ticket IS NULL, queue_ticket, id
                """, PARTICIPATION_MAPPER, activityId);
    }

    public List<Participation> findWaitlistedForUpdate(long activityId) {
        return jdbc.query("""
                SELECT id, activity_id, student_id, status, queue_ticket, created_at, updated_at
                FROM participation
                WHERE activity_id = ? AND status = 'WAITLISTED'
                ORDER BY queue_ticket ASC, id ASC
                FOR UPDATE
                """, PARTICIPATION_MAPPER, activityId);
    }

    public long nextQueueTicket(long activityId) {
        Long next = jdbc.queryForObject(
                "SELECT COALESCE(MAX(queue_ticket), 0) + 1 FROM participation WHERE activity_id = ?",
                Long.class, activityId);
        return next == null ? 1L : next;
    }

    public long insert(long activityId, long studentId, ParticipationStatus status, Long ticket, LocalDateTime now) {
        String sql = """
                INSERT INTO participation (activity_id, student_id, status, queue_ticket, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?)
                """;
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement ps = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
            ps.setLong(1, activityId);
            ps.setLong(2, studentId);
            ps.setString(3, status.name());
            if (ticket == null) {
                ps.setObject(4, null);
            } else {
                ps.setLong(4, ticket);
            }
            ps.setObject(5, now);
            ps.setObject(6, now);
            return ps;
        }, keyHolder);
        return keyHolder.getKey().longValue();
    }

    public void updateStatus(long id, ParticipationStatus status, LocalDateTime now) {
        jdbc.update("UPDATE participation SET status = ?, updated_at = ? WHERE id = ?", status.name(), now, id);
    }

    public void updateStatusAndTicket(long id, ParticipationStatus status, long ticket, LocalDateTime now) {
        jdbc.update("UPDATE participation SET status = ?, queue_ticket = ?, updated_at = ? WHERE id = ?",
                status.name(), ticket, now, id);
    }

    public int countConfirmed(long activityId) {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM participation WHERE activity_id = ? AND status = 'CONFIRMED'",
                Integer.class, activityId);
        return count == null ? 0 : count;
    }

    public int countByStatus(long activityId, ParticipationStatus status) {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM participation WHERE activity_id = ? AND status = ?",
                Integer.class, activityId, status.name());
        return count == null ? 0 : count;
    }

    public List<Long> findConfirmedActivityIds(long studentId) {
        return jdbc.queryForList("""
                SELECT activity_id
                FROM participation
                WHERE student_id = ? AND status = 'CONFIRMED'
                """, Long.class, studentId);
    }

    public Optional<ConflictInfo> findConflict(long studentId, LocalDateTime startAt, LocalDateTime endAt) {
        return jdbc.query("""
                SELECT a.id, a.title, a.start_at, a.end_at
                FROM participation p
                JOIN activity a ON a.id = p.activity_id
                WHERE p.student_id = ?
                  AND p.status = 'CONFIRMED'
                  AND a.status = 'APPROVED'
                  AND a.start_at < ?
                  AND a.end_at > ?
                ORDER BY a.start_at, a.id
                LIMIT 1
                """, (rs, rowNum) -> new ConflictInfo(
                rs.getLong("id"),
                rs.getString("title"),
                rs.getTimestamp("start_at").toLocalDateTime(),
                rs.getTimestamp("end_at").toLocalDateTime()
        ), studentId, endAt, startAt).stream().findFirst();
    }

    public void insertLog(String requestId, long activityId, long operatorUserId, long subjectStudentId,
                          String action, String fromStatus, String toStatus, String reasonCode,
                          String detail, LocalDateTime now) {
        jdbc.update("""
                INSERT INTO operation_log (request_id, activity_id, operator_user_id, subject_student_id,
                    action, from_status, to_status, reason_code, detail, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, requestId, activityId, operatorUserId, subjectStudentId, action, fromStatus, toStatus,
                reasonCode, detail, now);
    }

    public Optional<OperationLog> findLatestReason(long activityId, long studentId) {
        return jdbc.query("""
                SELECT id, request_id, activity_id, operator_user_id, subject_student_id, action,
                       from_status, to_status, reason_code, detail, created_at
                FROM operation_log
                WHERE activity_id = ? AND subject_student_id = ? AND reason_code IS NOT NULL
                ORDER BY created_at DESC, id DESC
                LIMIT 1
                """, LOG_MAPPER, activityId, studentId).stream().findFirst();
    }

    public List<OperationLog> findLogsByActivity(long activityId) {
        return jdbc.query("""
                SELECT id, request_id, activity_id, operator_user_id, subject_student_id, action,
                       from_status, to_status, reason_code, detail, created_at
                FROM operation_log
                WHERE activity_id = ?
                ORDER BY created_at, id
                """, LOG_MAPPER, activityId);
    }
}
