package com.campus.event;

import com.campus.event.support.ApiResponse;
import com.campus.event.support.ApiSession;
import com.campus.event.service.NotificationService;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;

import java.sql.PreparedStatement;
import java.sql.Statement;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * End-to-end checks against a real Spring context, HTTP server, session/CSRF
 * security chain and real MySQL test schema. The test clock is fixed so the
 * business scenarios remain reproducible.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Import(CampusEventIntegrationTest.FixedClockConfig.class)
class CampusEventIntegrationTest {

    static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 27, 10, 0);
    static final String PASSWORD = "Test@12345";
    static final DateTimeFormatter API_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");

    static final long ADMIN_MAIN = 1;
    static final long ADMIN_EAST = 2;
    static final long ORGANIZER_MAIN = 3;
    static final long ORGANIZER_EAST = 4;
    static final long STUDENT1 = 11;
    static final long STUDENT2 = 12;
    static final long STUDENT3 = 13;
    static final long STUDENT4 = 14;
    static final long STUDENT5 = 15;

    @TestConfiguration
    static class FixedClockConfig {
        @Bean
        @Primary
        Clock fixedClock() {
            return Clock.fixed(NOW.atZone(CampusEventApplication.APP_ZONE).toInstant(),
                    CampusEventApplication.APP_ZONE);
        }
    }

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    PasswordEncoder passwordEncoder;

    @Autowired
    NotificationService notificationService;

    @LocalServerPort
    int port;

    @BeforeEach
    void resetDatabaseAndFixtures() {
        for (String table : List.of("notification", "operation_log", "activity_review", "participation",
                "activity_allowed_campus", "activity_tag", "activity", "availability",
                "student_interest", "app_user", "interest_tag", "campus")) {
            jdbc.update("DELETE FROM " + table);
        }
        jdbc.update("INSERT INTO campus (id, code, name) VALUES (1, 'MAIN', '主校区'), (2, 'EAST', '东校区')");
        jdbc.update("INSERT INTO interest_tag (id, name) VALUES (1, '编程'), (2, '人工智能'), (3, '学术'), (4, '音乐')");
        String hash = passwordEncoder.encode(PASSWORD);
        insertUser(ADMIN_MAIN, "admin_main", "CAMPUS_ADMIN", 1, null, hash);
        insertUser(ADMIN_EAST, "admin_east", "CAMPUS_ADMIN", 2, null, hash);
        insertUser(ORGANIZER_MAIN, "organizer_zhou", "ORGANIZER", 1, null, hash);
        insertUser(ORGANIZER_EAST, "organizer_lin", "ORGANIZER", 2, null, hash);
        insertUser(STUDENT1, "student1", "STUDENT", 1, 2, hash);
        insertUser(STUDENT2, "student2", "STUDENT", 1, 2, hash);
        insertUser(STUDENT3, "student3", "STUDENT", 1, 1, hash);
        insertUser(STUDENT4, "student4", "STUDENT", 2, 2, hash);
        insertUser(STUDENT5, "student5", "STUDENT", 1, 3, hash);
    }

    // ------------------------------------------------------------------
    // Security and role boundaries
    // ------------------------------------------------------------------

    @Test
    void authenticationRoleBoundariesAndLogout() {
        ApiSession anonymous = api();
        assertEquals(401, anonymous.get("/api/student/recommendations").status());
        assertEquals("UNAUTHORIZED", anonymous.get("/api/auth/me").code());

        ApiResponse wrongPassword = api().login("student1", "not-the-password");
        assertEquals(401, wrongPassword.status());
        assertEquals("INVALID_CREDENTIALS", wrongPassword.code());

        ApiSession student = api().loggedIn("student1", PASSWORD);
        JsonNode me = student.get("/api/auth/me").body();
        assertEquals("student1", me.path("username").asText());
        assertEquals("STUDENT", me.path("role").asText());
        assertEquals(2, me.path("grade").asInt());
        assertEquals(403, student.get("/api/organizer/activities").status());
        assertEquals(403, student.get("/api/admin/activities").status());
        assertEquals(403, student.get("/api/admin/statistics").status());

        ApiSession organizer = api().loggedIn("organizer_zhou", PASSWORD);
        assertEquals(403, organizer.get("/api/student/participations").status());
        assertEquals(403, organizer.post("/api/student/activities/999/register").status());
        assertEquals(403, organizer.get("/api/admin/activities").status());

        ApiSession admin = api().loggedIn("admin_main", PASSWORD);
        assertEquals(403, admin.get("/api/organizer/activities").status());
        assertEquals(403, admin.get("/api/student/recommendations").status());

        assertEquals(200, student.post("/api/auth/logout").status());
        assertEquals(401, student.get("/api/auth/me").status());
    }

    // ------------------------------------------------------------------
    // Organizer -> admin review -> student visibility
    // ------------------------------------------------------------------

    @Test
    void activityLifecycleReviewAndCrossCampusScope() {
        ApiSession organizer = api().loggedIn("organizer_zhou", PASSWORD);
        LocalDateTime start = LocalDateTime.of(2026, 12, 29, 14, 0);
        Map<String, Object> request = activityPayload("测试活动：分布式系统讲座",
                start, start.plusHours(2), 10, List.of(1L, 2L), List.of(1L, 2L));

        ApiResponse created = organizer.post("/api/organizer/activities", request);
        assertEquals(201, created.status(), created.body().toString());
        long id = created.body().path("id").asLong();
        assertEquals("DRAFT", created.body().path("status").asText());
        assertEquals("organizer_zhou", created.body().path("organizerName").asText());
        assertEquals(2, created.body().path("tags").size());
        assertEquals(2, created.body().path("allowedCampuses").size());

        ApiSession student = api().loggedIn("student1", PASSWORD);
        assertTrue(findByTitle(student.get("/api/student/recommendations").body(),
                "测试活动：分布式系统讲座") == null, "草稿不应进入推荐列表");

        ApiResponse submitted = organizer.post("/api/organizer/activities/" + id + "/submit");
        assertEquals(200, submitted.status());
        assertEquals("PENDING", submitted.body().path("status").asText());
        assertEquals("SUBMIT", submitted.body().path("reviews").get(0).path("action").asText());

        ApiResponse lockedEdit = organizer.put("/api/organizer/activities/" + id, request);
        assertEquals(409, lockedEdit.status());
        assertEquals("ACTIVITY_LOCKED", lockedEdit.code());

        ApiSession anotherOrganizer = api().loggedIn("organizer_lin", PASSWORD);
        ApiResponse anotherOwnersView = anotherOrganizer.get("/api/organizer/activities/" + id);
        assertEquals(403, anotherOwnersView.status());
        assertEquals("NOT_ACTIVITY_OWNER", anotherOwnersView.code());

        ApiSession eastAdmin = api().loggedIn("admin_east", PASSWORD);
        ApiResponse crossReview = eastAdmin.post("/api/admin/activities/" + id + "/approve");
        assertEquals(403, crossReview.status());
        assertEquals("CROSS_CAMPUS_REVIEW", crossReview.code());
        assertFalse(containsId(eastAdmin.get("/api/admin/activities").body(), id), "东校区管理员不应看到主校区活动");

        ApiSession mainAdmin = api().loggedIn("admin_main", PASSWORD);
        assertEquals(200, mainAdmin.get("/api/admin/activities").status());
        assertTrue(containsId(mainAdmin.get("/api/admin/activities?status=PENDING").body(), id));
        ApiResponse approved = mainAdmin.post("/api/admin/activities/" + id + "/approve");
        assertEquals(200, approved.status());
        assertEquals("APPROVED", approved.body().path("status").asText());
        assertEquals(2, approved.body().path("reviews").size());
        assertEquals("SUBMIT", approved.body().path("reviews").get(0).path("action").asText());
        assertEquals("APPROVE", approved.body().path("reviews").get(1).path("action").asText());
        assertTrue(approved.body().path("reviewedAt").asText().startsWith("2026-12-27T10:00"));

        JsonNode recommendation = findByTitle(student.get("/api/student/recommendations").body(),
                "测试活动：分布式系统讲座");
        assertNotNull(recommendation, "审核通过后学生应能看到活动");
        assertEquals("AVAILABLE", recommendation.path("actionState").asText());
        assertEquals(20.0, recommendation.path("totalScore").asDouble(), 0.0001);
        assertEquals(3, recommendation.path("scoreDetails").size());

        ApiResponse editApproved = organizer.put("/api/organizer/activities/" + id, request);
        assertEquals(409, editApproved.status());
        ApiResponse approveAgain = mainAdmin.post("/api/admin/activities/" + id + "/approve");
        assertEquals(409, approveAgain.status());
        assertEquals("INVALID_STATUS", approveAgain.code());

        JsonNode stats = mainAdmin.get("/api/admin/statistics").body();
        assertEquals(1, stats.path("approvedActivityCount").asInt());
        assertEquals(10, stats.path("capacityTotal").asInt());
        assertEquals(0, stats.path("confirmedTotal").asInt());
        assertEquals(0, stats.path("activities").get(0).path("confirmed").asInt());
        assertEquals(0, eastAdmin.get("/api/admin/statistics").body().path("approvedActivityCount").asInt());

        ApiResponse eastActivity = anotherOrganizer.post("/api/organizer/activities",
                activityPayloadWithCampus("东校区只读测试", start, start.plusHours(1), 5, List.of(), List.of(2L), 2L));
        assertEquals(201, eastActivity.status());
        long eastActivityId = eastActivity.body().path("id").asLong();
        assertEquals(403, organizer.put("/api/organizer/activities/" + eastActivityId, request).status());
    }

    @Test
    void rejectionRequiresReasonAndRejectedActivityCanBeEditedAndResubmitted() {
        ApiSession organizer = api().loggedIn("organizer_zhou", PASSWORD);
        ApiSession admin = api().loggedIn("admin_main", PASSWORD);
        LocalDateTime start = NOW.plusDays(3);
        long id = organizer.post("/api/organizer/activities",
                activityPayload("待驳回的活动", start, start.plusHours(1), 8, List.of(1L), List.of(1L)))
                .body().path("id").asLong();
        assertEquals("PENDING", organizer.post("/api/organizer/activities/" + id + "/submit")
                .body().path("status").asText());

        ApiResponse emptyReason = admin.post("/api/admin/activities/" + id + "/reject", Map.of("reason", "   "));
        assertEquals(400, emptyReason.status());
        assertEquals("REJECT_REASON_REQUIRED", emptyReason.code());

        ApiResponse rejected = admin.post("/api/admin/activities/" + id + "/reject",
                Map.of("reason", "请补充活动流程后重新提交"));
        assertEquals(200, rejected.status());
        assertEquals("REJECTED", rejected.body().path("status").asText());
        assertEquals("请补充活动流程后重新提交", rejected.body().path("rejectReason").asText());
        assertEquals("REJECT", rejected.body().path("reviews").get(1).path("action").asText());

        Map<String, Object> edited = activityPayload("已按意见补充的活动", start, start.plusHours(1), 12,
                List.of(1L, 3L), List.of(1L, 2L));
        // Updating clears the current rejection banner but keeps the review history.
        ApiResponse updated = organizer.put("/api/organizer/activities/" + id, edited);
        assertEquals(200, updated.status(), updated.body().toString());
        assertEquals("DRAFT", updated.body().path("status").asText());
        assertTrue(updated.body().path("rejectReason").isMissingNode() || updated.body().path("rejectReason").isNull());
        assertEquals(2, updated.body().path("reviews").size());
        assertEquals("REJECT", updated.body().path("reviews").get(1).path("action").asText());

        assertEquals("PENDING", organizer.post("/api/organizer/activities/" + id + "/submit")
                .body().path("status").asText());
        ApiResponse approved = admin.post("/api/admin/activities/" + id + "/approve");
        assertEquals("APPROVED", approved.body().path("status").asText());
        JsonNode reviews = approved.body().path("reviews");
        assertEquals(4, reviews.size());
        assertEquals("SUBMIT", reviews.get(0).path("action").asText());
        assertEquals("REJECT", reviews.get(1).path("action").asText());
        assertEquals("SUBMIT", reviews.get(2).path("action").asText());
        assertEquals("APPROVE", reviews.get(3).path("action").asText());
    }

    // ------------------------------------------------------------------
    // Preferences and explainable recommendation
    // ------------------------------------------------------------------

    @Test
    void recommendationIsExplainableAndKeepsEligibilitySeparate() {
        setInterests(STUDENT1, 1L);
        jdbc.update("INSERT INTO availability (student_id, start_at, end_at) VALUES (?, ?, ?)",
                STUDENT1, NOW.plusHours(5).plusMinutes(30), NOW.plusHours(6).plusMinutes(45));
        LocalDateTime start = NOW.plusHours(6); // 16:00–17:00, availability covers 45 minutes
        long regular = insertActivity(ORGANIZER_MAIN, 1, "编程进阶讲座",
                start, start.plusHours(1), 5, 1, 4, "APPROVED", List.of(1L, 2L), List.of(1L));
        long seniorOnly = insertActivity(ORGANIZER_MAIN, 1, "高年级AI研讨",
                start, start.plusHours(1), 5, 3, 4, "APPROVED", List.of(1L, 2L), List.of(1L));

        ApiSession student1 = api().loggedIn("student1", PASSWORD);
        JsonNode recs = student1.get("/api/student/recommendations").body();
        JsonNode regularView = findByTitle(recs, "编程进阶讲座");
        JsonNode seniorView = findByTitle(recs, "高年级AI研讨");
        assertNotNull(regularView);
        assertNotNull(seniorView);

        assertEquals(67.5, regularView.path("totalScore").asDouble(), 0.0001);
        assertEquals(25.0, regularView.path("interestScore").asDouble(), 0.0001);
        assertEquals(20.0, regularView.path("campusScore").asDouble(), 0.0001);
        assertEquals(22.5, regularView.path("timeScore").asDouble(), 0.0001);
        assertTrue(regularView.path("reason").asText().contains("45/60"));
        assertEquals("AVAILABLE", regularView.path("actionState").asText());
        assertEquals(3, regularView.path("scoreDetails").size());

        assertEquals(67.5, seniorView.path("totalScore").asDouble(), 0.0001,
                "不合格的活动仍参加排序，不能被提前过滤");
        assertEquals("INELIGIBLE", seniorView.path("actionState").asText());
        assertFalse(seniorView.path("eligible").asBoolean());
        assertTrue(seniorView.path("blockingReasons").get(0).asText().contains("年级"));
        ApiResponse ineligibleRegistration = student1.post("/api/student/activities/" + seniorOnly + "/register");
        assertEquals(409, ineligibleRegistration.status());
        assertEquals("GRADE_MISMATCH", ineligibleRegistration.code());
        assertEquals(0, countConfirmed(seniorOnly));

        // A cross-campus student is not allowed to attend a MAIN-only event even with a
        // good interest match. Cross-campus scoring and eligibility are distinct.
        setInterests(STUDENT4, 2L);
        ApiSession eastStudent = api().loggedIn("student4", PASSWORD);
        JsonNode eastView = findByTitle(eastStudent.get("/api/student/recommendations").body(), "编程进阶讲座");
        assertNotNull(eastView);
        assertEquals(0.0, eastView.path("campusScore").asDouble(), 0.0001);
        assertEquals("INELIGIBLE", eastView.path("actionState").asText());
        ApiResponse wrongCampus = eastStudent.post("/api/student/activities/" + regular + "/register");
        assertEquals(409, wrongCampus.status());
        assertEquals("CAMPUS_NOT_ALLOWED", wrongCampus.code());

        ApiResponse saved = student1.put("/api/student/preferences", Map.of(
                "interestTagIds", List.of(3), "availabilities", List.of()));
        assertEquals(200, saved.status(), saved.body().toString());
        assertEquals(1, saved.body().path("interests").size());
        assertEquals(0, saved.body().path("availabilities").size());
        JsonNode after = findByTitle(student1.get("/api/student/recommendations").body(), "编程进阶讲座");
        assertEquals(20.0, after.path("totalScore").asDouble(), 0.0001,
                "取消兴趣与空闲时间后只保留同校区20分");
        assertTrue(after.path("reason").asText().contains("未命中"));
        assertEquals("AVAILABLE", after.path("actionState").asText());
        assertEquals(200, student1.post("/api/student/activities/" + regular + "/register").status(),
                "空闲时间只影响推荐，不影响报名资格");

        ApiResponse badSlot = student1.put("/api/student/preferences", Map.of(
                "interestTagIds", List.of(1), "availabilities",
                List.of(Map.of("startAt", "2026-12-28T10:00:00", "endAt", "2026-12-28T09:00:00"))));
        assertEquals(400, badSlot.status());
        assertEquals("INVALID_AVAILABILITY", badSlot.code());
        ApiResponse badTag = student1.put("/api/student/preferences", Map.of(
                "interestTagIds", List.of(999), "availabilities", List.of()));
        assertEquals(400, badTag.status());
        assertEquals("UNKNOWN_TAG", badTag.code());
    }

    // ------------------------------------------------------------------
    // Sequential core rules: waitlist, skip, promotion, idempotency
    // ------------------------------------------------------------------

    @Test
    void registrationRulesWaitlistSkipPromotionAndIdempotency() {
        long a = insertActivity(ORGANIZER_MAIN, 1, "算法竞赛（一席）",
                NOW.plusHours(2), NOW.plusHours(4), 1, 1, 4, "APPROVED", List.of(1L), List.of(1L));
        long b = insertActivity(ORGANIZER_MAIN, 1, "冲突的机器人沙龙",
                NOW.plusHours(3), NOW.plusHours(5), 10, 1, 4, "APPROVED", List.of(1L), List.of(1L));

        ApiSession s1 = api().loggedIn("student1", PASSWORD);
        ApiSession s2 = api().loggedIn("student2", PASSWORD);
        ApiSession s3 = api().loggedIn("student3", PASSWORD);

        ApiResponse first = s1.post("/api/student/activities/" + a + "/register");
        assertEquals(200, first.status(), first.body().toString());
        assertEquals("REGISTERED", first.code());
        assertEquals("CONFIRMED", first.body().path("status").asText());
        ApiResponse repeat = s1.post("/api/student/activities/" + a + "/register");
        assertEquals(200, repeat.status());
        assertEquals("ALREADY_REGISTERED", repeat.code());
        assertEquals(1, countConfirmed(a));
        assertEquals(1, logCount(a, null, "REGISTER"));
        assertEquals("ALREADY_REGISTERED", s1.post("/api/student/activities/" + a + "/waitlist").code());

        JsonNode second = s2.post("/api/student/activities/" + a + "/waitlist").body();
        assertEquals("WAITLISTED", second.path("code").asText(), second.toString());
        assertEquals(1, second.path("queueTicket").asLong());
        assertEquals("ALREADY_WAITLISTED", s2.post("/api/student/activities/" + a + "/waitlist").code());
        JsonNode third = s3.post("/api/student/activities/" + a + "/waitlist").body();
        assertEquals("WAITLISTED", third.path("code").asText());
        assertEquals(2, third.path("queueTicket").asLong());
        assertEquals(1, countConfirmed(a));

        // Waiting does not lock the student's time: s2 may enroll in the overlapping B.
        ApiResponse s2EnrollsB = s2.post("/api/student/activities/" + b + "/register");
        assertEquals(200, s2EnrollsB.status(), s2EnrollsB.body().toString());
        assertEquals("CONFIRMED", s2EnrollsB.body().path("status").asText());
        assertEquals("WAITLISTED", participationStatus(a, STUDENT2));

        ApiResponse cancelled = s1.delete("/api/student/activities/" + a + "/registration");
        assertEquals(200, cancelled.status(), cancelled.body().toString());
        assertEquals("CANCELLED", cancelled.code());
        assertEquals("CANCELLED", cancelled.body().path("status").asText());
        assertEquals("SKIPPED", participationStatus(a, STUDENT2), "队首因时间冲突被跳过");
        assertEquals("CONFIRMED", participationStatus(a, STUDENT3), "下一位合格者递补");
        assertEquals(1, countConfirmed(a));
        assertEquals(0, countStatus(a, "WAITLISTED"));

        Map<String, Object> skipLog = jdbc.queryForMap("""
                SELECT reason_code, detail FROM operation_log
                WHERE activity_id = ? AND subject_student_id = ? AND action = 'PROMOTE_SKIP'
                """, a, STUDENT2);
        assertEquals("TIME_CONFLICT", skipLog.get("reason_code"));
        assertTrue(String.valueOf(skipLog.get("detail")).contains("冲突的机器人沙龙"));
        assertTrue(String.valueOf(skipLog.get("detail")).contains("候补号 1"));
        String promoteDetail = jdbc.queryForObject("""
                SELECT detail FROM operation_log WHERE activity_id = ? AND subject_student_id = ? AND action = 'PROMOTE'
                """, String.class, a, STUDENT3);
        assertTrue(promoteDetail.contains("候补号 2"));

        // Replaying cancel is idempotent and does not run dispatch a second time.
        ApiResponse replay = s1.delete("/api/student/activities/" + a + "/registration");
        assertEquals(200, replay.status());
        assertEquals("ALREADY_CANCELLED", replay.code());
        assertEquals(1, logCount(a, STUDENT1, "CANCEL"));
        assertEquals(1, logCount(a, STUDENT3, "PROMOTE"));
        assertEquals(1, logCount(a, STUDENT2, "PROMOTE_SKIP"));
        assertEquals("CONFIRMED", participationStatus(a, STUDENT3));
        assertEquals(1, countConfirmed(a));

        // A skipped student is not revived automatically. After releasing the conflict,
        // they may rejoin behind the queue tail and receive a brand new ticket.
        assertEquals("CANCELLED", s2.delete("/api/student/activities/" + b + "/registration").body().path("status").asText());
        ApiResponse rejoined = s2.post("/api/student/activities/" + a + "/waitlist");
        assertEquals("WAITLISTED", rejoined.code(), rejoined.body().toString());
        assertEquals(3, rejoined.body().path("queueTicket").asLong());
        assertEquals("WAITLISTED", participationStatus(a, STUDENT2));

        assertEquals("WITHDRAWN", s2.delete("/api/student/activities/" + a + "/waitlist").body().path("status").asText());
        assertEquals("ALREADY_WITHDRAWN", s2.delete("/api/student/activities/" + a + "/waitlist").code());
        assertEquals(1, countConfirmed(a));

        // The only remaining waitlisted student has already withdrawn. Cancelling the
        // last confirmed student must therefore leave a vacant seat, not resurrect them.
        assertEquals("CANCELLED", s3.delete("/api/student/activities/" + a + "/registration").body().path("status").asText());
        assertEquals(0, countConfirmed(a));
        assertEquals("WITHDRAWN", participationStatus(a, STUDENT2));
        ApiResponse tooEarlyForWaitlist = s2.post("/api/student/activities/" + a + "/waitlist");
        assertEquals(409, tooEarlyForWaitlist.status());
        assertEquals("NOT_FULL", tooEarlyForWaitlist.code());
        assertEquals("WITHDRAWN", participationStatus(a, STUDENT2), "未被递补时应保持已退出状态");
    }

    @Test
    void timeIntervalsAreHalfOpenAndRegistrationWindowClosesAllWrites() {
        LocalDateTime start = NOW.plusHours(2);
        long first = insertActivity(ORGANIZER_MAIN, 1, "第一场",
                start, start.plusHours(1), 5, 1, 4, "APPROVED", List.of(), List.of(1L));
        long adjacent = insertActivity(ORGANIZER_MAIN, 1, "首尾相接的下一场",
                start.plusHours(1), start.plusHours(2), 5, 1, 4, "APPROVED", List.of(), List.of(1L));
        long overlapping = insertActivity(ORGANIZER_MAIN, 1, "重叠一小时的第三场",
                start.plusMinutes(30), start.plusMinutes(90), 5, 1, 4, "APPROVED", List.of(), List.of(1L));

        ApiSession s1 = api().loggedIn("student1", PASSWORD);
        assertEquals(200, s1.post("/api/student/activities/" + first + "/register").status());
        ApiResponse conflict = s1.post("/api/student/activities/" + overlapping + "/register");
        assertEquals(409, conflict.status());
        assertEquals("TIME_CONFLICT", conflict.code());
        assertTrue(conflict.body().path("message").asText().contains("第一场"));
        assertEquals(200, s1.post("/api/student/activities/" + adjacent + "/register").status(),
                "前一场结束时刻恰好等于下一场开始，不算冲突");
        assertEquals("CONFIRMED", participationStatus(first, STUDENT1));
        assertEquals("CONFIRMED", participationStatus(adjacent, STUDENT1));
        assertEquals("NOT_REGISTERED", participationStatus(overlapping, STUDENT1)); // absent

        long closing = insertActivity(ORGANIZER_MAIN, 1, "报名已截止的活动",
                NOW.plusHours(1), NOW.plusHours(2), 3, 1, 4, "APPROVED", List.of(), List.of(1L));
        jdbc.update("UPDATE activity SET reg_end_at = ? WHERE id = ?", NOW.minusMinutes(1), closing);
        ApiResponse closedRegister = s1.post("/api/student/activities/" + closing + "/register");
        assertEquals(409, closedRegister.status());
        assertEquals("WINDOW_CLOSED", closedRegister.code());
        jdbc.update("INSERT INTO participation (activity_id, student_id, status, created_at, updated_at) VALUES (?, ?, 'CONFIRMED', ?, ?)",
                closing, STUDENT1, NOW.minusHours(1), NOW.minusHours(1));
        ApiResponse closedCancel = s1.delete("/api/student/activities/" + closing + "/registration");
        assertEquals(409, closedCancel.status());
        assertEquals("WINDOW_CLOSED", closedCancel.code());
        assertEquals("CONFIRMED", participationStatus(closing, STUDENT1));
        JsonNode closedView = findByTitle(s1.get("/api/student/recommendations").body(), "报名已截止的活动");
        assertNotNull(closedView);
        assertEquals("CLOSED", closedView.path("actionState").asText(),
                "截止后界面动作必须显示已截止，不能继续展示可取消按钮");
        assertEquals("CONFIRMED", closedView.path("myStatus").asText(), "已确认记录仍然保留并有效");
        assertFalse(closedView.path("registrationOpen").asBoolean());
    }

    // ------------------------------------------------------------------
    // Real concurrent HTTP requests against MySQL
    // ------------------------------------------------------------------

    @Test
    @Timeout(120)
    void concurrentLastSeatHasExactlyOneWinnerEveryRound() throws Exception {
        ApiSession s1 = api().loggedIn("student1", PASSWORD);
        ApiSession s2 = api().loggedIn("student2", PASSWORD);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            for (int round = 1; round <= 50; round++) {
                clearEnrollmentState();
                long activity = insertActivity(ORGANIZER_MAIN, 1, "并发抢最后一席-" + round,
                        NOW.plusHours(2), NOW.plusHours(4), 1, 1, 4, "APPROVED", List.of(), List.of(1L));
                List<ApiResponse> race = concurrently(pool, 2, i -> i == 0
                        ? s1.post("/api/student/activities/" + activity + "/register")
                        : s2.post("/api/student/activities/" + activity + "/register"));
                ApiResponse r1 = race.get(0);
                ApiResponse r2 = race.get(1);
                long successes = List.of(r1, r2).stream().filter(r -> r.status() == 200 && "REGISTERED".equals(r.code())).count();
                long full = List.of(r1, r2).stream().filter(r -> r.status() == 409 && "FULL".equals(r.code())).count();
                assertEquals(1, successes, "round " + round + " responses=" + r1.body() + " / " + r2.body());
                assertEquals(1, full, "round " + round);
                assertEquals(1, countConfirmed(activity), "round " + round);
                assertEquals(1, logCount(activity, null, "REGISTER"), "round " + round);
            }
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    @Timeout(120)
    void concurrentDuplicateRegistrationNeverDoubleBooksSeat() throws Exception {
        ApiSession[] sessions = new ApiSession[4];
        for (int i = 0; i < sessions.length; i++) {
            sessions[i] = api().loggedIn("student1", PASSWORD);
        }
        ExecutorService pool = Executors.newFixedThreadPool(4);
        try {
            for (int round = 1; round <= 20; round++) {
                clearEnrollmentState();
                long activity = insertActivity(ORGANIZER_MAIN, 1, "重复提交同一活动-" + round,
                        NOW.plusHours(2), NOW.plusHours(4), 5, 1, 4, "APPROVED", List.of(), List.of(1L));
                List<ApiResponse> responses = concurrently(pool, sessions.length, i -> sessions[i].post(
                        "/api/student/activities/" + activity + "/register"));
                assertEquals(1, responses.stream().filter(r -> "REGISTERED".equals(r.code())).count(), "round " + round);
                assertEquals(3, responses.stream().filter(r -> "ALREADY_REGISTERED".equals(r.code())).count(), "round " + round);
                assertTrue(responses.stream().allMatch(r -> r.status() == 200), "round " + round + " " + responses);
                assertEquals(1, countConfirmed(activity), "round " + round);
                assertEquals(1, jdbc.queryForObject(
                        "SELECT COUNT(*) FROM participation WHERE activity_id = ?", Integer.class, activity), "round " + round);
                assertEquals(1, logCount(activity, null, "REGISTER"), "round " + round);
            }
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    @Timeout(120)
    void concurrentRegistrationsForOverlappingActivitiesCannotBothSucceed() throws Exception {
        ApiSession s1a = api().loggedIn("student1", PASSWORD);
        ApiSession s1b = api().loggedIn("student1", PASSWORD);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            for (int round = 1; round <= 25; round++) {
                clearEnrollmentState();
                long morning = insertActivity(ORGANIZER_MAIN, 1, "时间重叠-A-" + round,
                        NOW.plusHours(2), NOW.plusHours(4), 10, 1, 4, "APPROVED", List.of(), List.of(1L));
                long overlapping = insertActivity(ORGANIZER_MAIN, 1, "时间重叠-B-" + round,
                        NOW.plusHours(3), NOW.plusHours(5), 10, 1, 4, "APPROVED", List.of(), List.of(1L));
                // Swap which session requests which activity to cover both lock orders.
                ApiSession firstSession = round % 2 == 0 ? s1a : s1b;
                ApiSession secondSession = round % 2 == 0 ? s1b : s1a;
                long firstId = round % 2 == 0 ? morning : overlapping;
                long secondId = round % 2 == 0 ? overlapping : morning;
                List<ApiResponse> responses = concurrently(pool, 2, i -> i == 0
                        ? firstSession.post("/api/student/activities/" + firstId + "/register")
                        : secondSession.post("/api/student/activities/" + secondId + "/register"));
                assertEquals(1, responses.stream().filter(r -> r.status() == 200 && "REGISTERED".equals(r.code())).count(),
                        "round " + round + " " + responses);
                assertEquals(1, responses.stream().filter(r -> r.status() == 409 && "TIME_CONFLICT".equals(r.code())).count(),
                        "round " + round + " " + responses);
                int confirmedRows = jdbc.queryForObject(
                        "SELECT COUNT(*) FROM participation WHERE student_id = ? AND status = 'CONFIRMED'",
                        Integer.class, STUDENT1);
                assertEquals(1, confirmedRows, "round " + round);
                assertEquals(1, countConfirmed(morning) + countConfirmed(overlapping), "round " + round);
            }
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    @Timeout(120)
    void concurrentDuplicateCancelDispatchesOnlyOnce() throws Exception {
        ApiSession[] cancelClients = new ApiSession[2];
        for (int i = 0; i < cancelClients.length; i++) {
            cancelClients[i] = api().loggedIn("student1", PASSWORD);
        }
        ApiSession s1Setup = api().loggedIn("student1", PASSWORD);
        ApiSession s2 = api().loggedIn("student2", PASSWORD);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            for (int round = 1; round <= 20; round++) {
                clearEnrollmentState();
                long activity = insertActivity(ORGANIZER_MAIN, 1, "并发重复取消-" + round,
                        NOW.plusHours(2), NOW.plusHours(4), 1, 1, 4, "APPROVED", List.of(), List.of(1L));
                assertEquals(200, s1Setup.post("/api/student/activities/" + activity + "/register").status());
                assertEquals("WAITLISTED", s2.post("/api/student/activities/" + activity + "/waitlist").code());
                List<ApiResponse> responses = concurrently(pool, 2, i -> cancelClients[i].delete(
                        "/api/student/activities/" + activity + "/registration"));
                assertEquals(1, responses.stream().filter(r -> "CANCELLED".equals(r.code())).count(), "round " + round + " " + responses);
                assertEquals(1, responses.stream().filter(r -> "ALREADY_CANCELLED".equals(r.code())).count(), "round " + round + " " + responses);
                assertEquals(1, logCount(activity, STUDENT1, "CANCEL"), "round " + round);
                assertEquals(1, logCount(activity, STUDENT2, "PROMOTE"), "round " + round);
                assertEquals("CONFIRMED", participationStatus(activity, STUDENT2), "round " + round);
                assertEquals(1, countConfirmed(activity), "round " + round);
            }
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    @Timeout(120)
    void concurrentCancelAndNewEnrollmentCannotLetNewcomerJumpAheadOfEligibleWaitlist() throws Exception {
        ApiSession s1 = api().loggedIn("student1", PASSWORD);
        ApiSession s2 = api().loggedIn("student2", PASSWORD);
        ApiSession s3 = api().loggedIn("student3", PASSWORD);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            for (int round = 1; round <= 20; round++) {
                clearEnrollmentState();
                long activity = insertActivity(ORGANIZER_MAIN, 1, "取消与新报名竞争-" + round,
                        NOW.plusHours(2), NOW.plusHours(4), 1, 1, 4, "APPROVED", List.of(), List.of(1L));
                assertEquals("REGISTERED", s1.post("/api/student/activities/" + activity + "/register").code());
                assertEquals("WAITLISTED", s2.post("/api/student/activities/" + activity + "/waitlist").code());
                List<ApiResponse> responses = concurrently(pool, 2, i -> i == 0
                        ? s1.delete("/api/student/activities/" + activity + "/registration")
                        : s3.post("/api/student/activities/" + activity + "/register"));
                ApiResponse cancelResponse = responses.get(0);
                ApiResponse newcomerResponse = responses.get(1);
                assertEquals("CANCELLED", cancelResponse.code(), "round " + round + " " + cancelResponse.body());
                assertEquals(409, newcomerResponse.status(), "round " + round + " " + newcomerResponse.body());
                assertEquals("FULL", newcomerResponse.code(), "round " + round + " " + newcomerResponse.body());
                assertEquals("CONFIRMED", participationStatus(activity, STUDENT2), "round " + round + " waitlist must not be jumped");
                assertEquals("NOT_REGISTERED", participationStatus(activity, STUDENT3),
                        "未成功报名的新生应保持无参与记录，不能被标记为候补跳过");
                assertEquals(1, countConfirmed(activity), "round " + round);
                assertEquals(1, logCount(activity, STUDENT2, "PROMOTE"), "round " + round);
                assertEquals(0, logCount(activity, STUDENT3, "REGISTER"), "round " + round);
            }
        } finally {
            pool.shutdownNow();
        }
    }

    // ------------------------------------------------------------------
    // Account administration and self-service password management
    // ------------------------------------------------------------------

    @Test
    void campusAdminManagesOnlyOwnCampusAccounts() {
        ApiSession admin = api().loggedIn("admin_main", PASSWORD);
        ApiSession eastAdmin = api().loggedIn("admin_east", PASSWORD);
        ApiSession student = api().loggedIn("student1", PASSWORD);
        ApiSession organizer = api().loggedIn("organizer_zhou", PASSWORD);

        // Only campus administrators can reach the account endpoints.
        assertEquals(403, student.get("/api/admin/users").status());
        assertEquals(403, organizer.get("/api/admin/users").status());

        ApiResponse mainList = admin.get("/api/admin/users");
        assertEquals(200, mainList.status(), mainList.body().toString());
        assertEquals(5, mainList.body().size(), "主校区应有4名学生和1名主办方，管理员账号不列入");
        for (JsonNode user : mainList.body()) {
            assertNotEquals("CAMPUS_ADMIN", user.path("role").asText());
            assertNotEquals("student4", user.path("username").asText());
            assertNotEquals("organizer_lin", user.path("username").asText());
            assertFalse(user.has("passwordHash"));
        }
        assertEquals(4, admin.get("/api/admin/users?role=STUDENT").body().size());
        assertEquals(1, admin.get("/api/admin/users?role=ORGANIZER").body().size());
        assertEquals(1, admin.get("/api/admin/users?keyword=student1").body().size());
        assertEquals(0, admin.get("/api/admin/users?enabled=false").body().size());
        assertEquals(400, admin.get("/api/admin/users?role=CAMPUS_ADMIN").status());
        assertEquals(400, admin.get("/api/admin/users?role=NOT_A_ROLE").status());

        // Campus isolation: East admin only sees East accounts and cannot edit Main's.
        JsonNode eastList = eastAdmin.get("/api/admin/users").body();
        assertEquals(2, eastList.size(), "东校区应有 student4 与 organizer_lin");
        Map<String, Object> mainUpdate = new LinkedHashMap<>();
        mainUpdate.put("username", "student1");
        mainUpdate.put("grade", 3);
        mainUpdate.put("enabled", true);
        ApiResponse crossCampus = eastAdmin.put("/api/admin/users/" + STUDENT1, mainUpdate);
        assertEquals(403, crossCampus.status());
        assertEquals("CROSS_CAMPUS_USER", crossCampus.code());

        // Create a student account and log in with it.
        Map<String, Object> create = new LinkedHashMap<>();
        create.put("username", "new_student");
        create.put("password", "NewPass@12345");
        create.put("role", "STUDENT");
        create.put("grade", 2);
        ApiResponse created = admin.post("/api/admin/users", create);
        assertEquals(201, created.status(), created.body().toString());
        long newStudentId = created.body().path("id").asLong();
        assertEquals("STUDENT", created.body().path("role").asText());
        assertEquals("主校区", created.body().path("campusName").asText());
        assertFalse(created.body().has("passwordHash"));
        ApiSession newStudent = api().loggedIn("new_student", "NewPass@12345");
        JsonNode me = newStudent.get("/api/auth/me").body();
        assertEquals("new_student", me.path("username").asText());
        assertEquals("STUDENT", me.path("role").asText());
        assertEquals(2, me.path("grade").asInt());

        // Duplicate names (case-insensitive), weak passwords and invalid role/grade combinations are rejected.
        create.put("username", "NEW_STUDENT");
        ApiResponse duplicate = admin.post("/api/admin/users", create);
        assertEquals(409, duplicate.status());
        assertEquals("USERNAME_TAKEN", duplicate.code());
        create.put("username", "weak_student");
        create.put("password", "short");
        assertEquals(400, admin.post("/api/admin/users", create).status());
        create.put("username", "no_grade_student");
        create.put("password", "NewPass@12345");
        create.remove("grade");
        assertEquals(400, admin.post("/api/admin/users", create).status());
        create.put("role", "CAMPUS_ADMIN");
        create.put("username", "new_admin");
        assertEquals(403, admin.post("/api/admin/users", create).status());
        create.put("role", "ORGANIZER");
        create.put("username", "organizer_with_grade");
        create.put("grade", 2);
        assertEquals(400, admin.post("/api/admin/users", create).status());
        create.remove("grade");
        create.put("username", "new_organizer");
        ApiResponse organizerCreated = admin.post("/api/admin/users", create);
        assertEquals(201, organizerCreated.status(), organizerCreated.body().toString());
        assertEquals("ORGANIZER", organizerCreated.body().path("role").asText());
        assertTrue(organizerCreated.body().path("grade").isMissingNode()
                || organizerCreated.body().path("grade").isNull());
        assertEquals(200, api().loggedIn("new_organizer", "NewPass@12345").get("/api/auth/me").status());

        // Edit login name and grade; the new name works and the old one no longer does.
        Map<String, Object> rename = new LinkedHashMap<>();
        rename.put("username", "renamed_student");
        rename.put("grade", 3);
        rename.put("enabled", true);
        ApiResponse updated = admin.put("/api/admin/users/" + newStudentId, rename);
        assertEquals(200, updated.status(), updated.body().toString());
        assertEquals("renamed_student", updated.body().path("username").asText());
        assertEquals(3, updated.body().path("grade").asInt());
        assertEquals(401, api().login("new_student", "NewPass@12345").status());
        ApiSession renamed = api().loggedIn("renamed_student", "NewPass@12345");
        assertEquals(3, renamed.get("/api/auth/me").body().path("grade").asInt());
        rename.put("username", "student1");
        ApiResponse duplicateRename = admin.put("/api/admin/users/" + newStudentId, rename);
        assertEquals(409, duplicateRename.status());
        assertEquals("USERNAME_TAKEN", duplicateRename.code());

        // Administrator accounts are not editable through user management.
        rename.put("username", "admin_main");
        rename.put("grade", null);
        ApiResponse editAdmin = admin.put("/api/admin/users/" + ADMIN_MAIN, rename);
        assertEquals(403, editAdmin.status());
        assertEquals("USER_NOT_MANAGEABLE", editAdmin.code());
        assertEquals(403, admin.post("/api/admin/users/" + ADMIN_MAIN + "/reset-password",
                Map.of("password", "Reset@12345")).status());
    }

    @Test
    void passwordResetDisableAndSelfServiceChangeInvalidateSessions() {
        ApiSession admin = api().loggedIn("admin_main", PASSWORD);
        ApiSession student = api().loggedIn("student1", PASSWORD);
        ApiSession otherSession = api().loggedIn("student1", PASSWORD);

        Map<String, Object> change = new LinkedHashMap<>();
        change.put("currentPassword", "not-the-password");
        change.put("newPassword", "Changed@12345");
        ApiResponse wrongCurrent = student.post("/api/auth/change-password", change);
        assertEquals(400, wrongCurrent.status());
        assertEquals("CURRENT_PASSWORD_WRONG", wrongCurrent.code());
        change.put("currentPassword", PASSWORD);
        change.put("newPassword", "short");
        assertEquals(400, student.post("/api/auth/change-password", change).status());
        change.put("newPassword", PASSWORD);
        ApiResponse unchanged = student.post("/api/auth/change-password", change);
        assertEquals(400, unchanged.status());
        assertEquals("PASSWORD_UNCHANGED", unchanged.code());

        change.put("newPassword", "Changed@12345");
        ApiResponse changed = student.post("/api/auth/change-password", change);
        assertEquals(200, changed.status(), changed.body().toString());
        assertEquals(200, student.get("/api/student/participations").status(), "当前会话应保持登录");
        assertEquals(401, otherSession.get("/api/student/participations").status(), "其他会话应失效");
        assertEquals(401, api().login("student1", PASSWORD).status(), "旧口令不能再登录");
        ApiSession changedLogin = api().loggedIn("student1", "Changed@12345");
        assertEquals(200, changedLogin.get("/api/auth/me").status());

        ApiResponse reset = admin.post("/api/admin/users/" + STUDENT1 + "/reset-password",
                Map.of("password", "Reset@12345"));
        assertEquals(200, reset.status(), reset.body().toString());
        assertEquals(401, changedLogin.get("/api/student/participations").status(), "重置后旧会话应失效");
        assertEquals(401, api().login("student1", "Changed@12345").status());
        ApiSession resetLogin = api().loggedIn("student1", "Reset@12345");
        assertEquals(200, resetLogin.get("/api/auth/me").status());

        // Disabling blocks the existing session and future logins; re-enabling restores login.
        ApiSession student2 = api().loggedIn("student2", PASSWORD);
        Map<String, Object> disable = new LinkedHashMap<>();
        disable.put("username", "student2");
        disable.put("grade", 2);
        disable.put("enabled", false);
        ApiResponse disabled = admin.put("/api/admin/users/" + STUDENT2, disable);
        assertEquals(200, disabled.status(), disabled.body().toString());
        assertFalse(disabled.body().path("enabled").asBoolean(true));
        assertEquals(401, student2.get("/api/student/participations").status(), "停用后已有会话应失效");
        ApiResponse blockedLogin = api().login("student2", PASSWORD);
        assertEquals(403, blockedLogin.status());
        assertEquals("ACCOUNT_DISABLED", blockedLogin.code());
        assertEquals(1, admin.get("/api/admin/users?enabled=false").body().size());
        disable.put("enabled", true);
        assertEquals(200, admin.put("/api/admin/users/" + STUDENT2, disable).status());
        assertEquals(200, api().loggedIn("student2", PASSWORD).get("/api/student/participations").status());
    }

    // ------------------------------------------------------------------
    // Activity information, notifications, search and statistics filters
    // ------------------------------------------------------------------

    @Test
    void activityLocationContactNotificationsAndStatisticsRange() {
        ApiSession organizer = api().loggedIn("organizer_zhou", PASSWORD);
        ApiSession admin = api().loggedIn("admin_main", PASSWORD);
        ApiSession student = api().loggedIn("student1", PASSWORD);
        LocalDateTime start = NOW.plusDays(2);

        Map<String, Object> missingLocation = activityPayload("缺少地点的活动", start, start.plusHours(2), 5,
                List.of(1L), List.of(1L));
        missingLocation.remove("location");
        assertEquals(400, organizer.post("/api/organizer/activities", missingLocation).status());

        Map<String, Object> payload = activityPayload("带地点的新活动", start, start.plusHours(2), 5,
                List.of(1L), List.of(1L));
        payload.put("location", "主校区 · 科学馆 101");
        payload.put("contact", "李老师 · li@campus.example");
        ApiResponse created = organizer.post("/api/organizer/activities", payload);
        assertEquals(201, created.status(), created.body().toString());
        long id = created.body().path("id").asLong();
        assertEquals("主校区 · 科学馆 101", created.body().path("location").asText());
        assertEquals("李老师 · li@campus.example", created.body().path("contact").asText());
        assertEquals("UPCOMING", created.body().path("phase").asText());

        assertEquals(200, organizer.post("/api/organizer/activities/" + id + "/submit").status());
        ApiResponse approved = admin.post("/api/admin/activities/" + id + "/approve");
        assertEquals(200, approved.status(), approved.body().toString());

        Map<String, Object> payload2 = activityPayload("第二个带地点的活动", start.plusHours(4), start.plusHours(5), 5,
                List.of(1L), List.of(1L));
        payload2.put("location", "主校区 · 第二报告厅");
        payload2.put("contact", "王老师 · wang@campus.example");
        long id2 = organizer.post("/api/organizer/activities", payload2).body().path("id").asLong();
        assertEquals(200, organizer.post("/api/organizer/activities/" + id2 + "/submit").status());
        assertEquals(200, admin.post("/api/admin/activities/" + id2 + "/approve").status());

        JsonNode firstPage = organizer.get("/api/notifications?page=1&size=1").body();
        assertEquals(2, firstPage.path("total").asInt());
        assertEquals(1, firstPage.path("items").size());
        assertEquals(2, firstPage.path("unreadCount").asInt());
        assertEquals("ACTIVITY_APPROVED", firstPage.path("items").get(0).path("type").asText());
        assertEquals(id2, firstPage.path("items").get(0).path("activityId").asLong());
        long notificationId = firstPage.path("items").get(0).path("id").asLong();

        assertEquals(404, student.post("/api/notifications/" + notificationId + "/read").status());
        assertEquals(200, organizer.post("/api/notifications/" + notificationId + "/read").status());
        assertEquals(1, organizer.get("/api/notifications/unread-count").body().path("count").asInt());
        assertEquals(200, organizer.post("/api/notifications/read-all").status());
        assertEquals(0, organizer.get("/api/notifications/unread-count").body().path("count").asInt());
        assertEquals(0, organizer.get("/api/notifications?unreadOnly=true").body().path("total").asInt());

        long endedId = insertActivity(ORGANIZER_MAIN, 1, "已结束的历史活动", NOW.minusHours(3), NOW.minusHours(1),
                10, 1, 4, "APPROVED", List.of(), List.of(1L));
        long ongoingId = insertActivity(ORGANIZER_MAIN, 1, "正在进行的活动", NOW.minusMinutes(10), NOW.plusMinutes(50),
                10, 1, 4, "APPROVED", List.of(), List.of(1L));
        assertTrue(endedId > 0 && ongoingId > 0);

        JsonNode endedPage = admin.get("/api/admin/activities/page?keyword=已结束").body();
        assertEquals(1, endedPage.path("total").asInt());
        assertEquals("ENDED", endedPage.path("items").get(0).path("phase").asText());
        assertEquals("ONGOING", admin.get("/api/admin/activities/page?keyword=正在进行").body()
                .path("items").get(0).path("phase").asText());

        assertEquals(4, admin.get("/api/admin/statistics").body().path("approvedActivityCount").asInt());
        JsonNode dayStats = admin.get("/api/admin/statistics?from=2026-12-27&to=2026-12-27").body();
        assertEquals(2, dayStats.path("approvedActivityCount").asInt());
        assertEquals("2026-12-27", dayStats.path("from").asText());
        assertEquals("2026-12-27", dayStats.path("to").asText());
        assertEquals("ONGOING", dayStats.path("activities").get(0).path("phase").asText());
        assertEquals(400, admin.get("/api/admin/statistics?from=2026-12-28&to=2026-12-27").status());

        JsonNode orgPage = organizer.get("/api/organizer/activities/page?keyword=带地点&page=1&size=1").body();
        assertEquals(2, orgPage.path("total").asInt());
        assertEquals(1, orgPage.path("items").size());
        assertEquals(2, orgPage.path("statusCounts").path("APPROVED").asInt());
        assertEquals(403, student.get("/api/organizer/activities/page").status());
    }

    @Test
    void waitlistSkipAndPromotionCreateNotifications() {
        ApiSession s1 = api().loggedIn("student1", PASSWORD);
        ApiSession s2 = api().loggedIn("student2", PASSWORD);
        ApiSession s3 = api().loggedIn("student3", PASSWORD);
        long activity = insertActivity(ORGANIZER_MAIN, 1, "候补通知主活动", NOW.plusHours(2), NOW.plusHours(4),
                1, 1, 4, "APPROVED", List.of(), List.of(1L));
        long conflict = insertActivity(ORGANIZER_MAIN, 1, "冲突活动", NOW.plusHours(2), NOW.plusHours(3),
                10, 1, 4, "APPROVED", List.of(), List.of(1L));
        assertEquals("REGISTERED", s1.post("/api/student/activities/" + activity + "/register").code());
        assertEquals("WAITLISTED", s2.post("/api/student/activities/" + activity + "/waitlist").code());
        assertEquals("REGISTERED", s2.post("/api/student/activities/" + conflict + "/register").code());
        assertEquals("WAITLISTED", s3.post("/api/student/activities/" + activity + "/waitlist").code());
        assertEquals("CANCELLED", s1.delete("/api/student/activities/" + activity + "/registration").code());
        assertEquals("SKIPPED", participationStatus(activity, STUDENT2));
        assertEquals("CONFIRMED", participationStatus(activity, STUDENT3));

        JsonNode skipped = s2.get("/api/notifications").body();
        assertEquals(1, skipped.path("total").asInt());
        assertEquals("WAITLIST_SKIPPED", skipped.path("items").get(0).path("type").asText());
        assertTrue(skipped.path("items").get(0).path("body").asText().contains("冲突活动"));
        assertTrue(skipped.path("items").get(0).path("body").asText().contains("时间冲突"));

        JsonNode promoted = s3.get("/api/notifications").body();
        assertEquals(1, promoted.path("total").asInt());
        assertEquals("WAITLIST_PROMOTED", promoted.path("items").get(0).path("type").asText());
        assertEquals("候补递补成功", promoted.path("items").get(0).path("title").asText());
        assertTrue(promoted.path("items").get(0).path("body").asText().contains("候补通知主活动"));
        assertEquals(0, s1.get("/api/notifications").body().path("total").asInt());
    }

    @Test
    void recommendationSearchSortPageAndListFiltersWork() {
        setInterests(STUDENT1, 1L, 2L, 3L);
        long a1 = insertActivity(ORGANIZER_MAIN, 1, "检索·人工智能入门", NOW.plusDays(2), NOW.plusDays(2).plusHours(2),
                10, 1, 4, "APPROVED", List.of(2L), List.of(1L, 2L));
        long a2 = insertActivity(ORGANIZER_MAIN, 1, "检索·音乐赏析", NOW.plusDays(3), NOW.plusDays(3).plusHours(2),
                10, 1, 4, "APPROVED", List.of(4L), List.of(1L));
        long a3 = insertActivity(ORGANIZER_EAST, 2, "检索·东校区编程角", NOW.plusDays(4), NOW.plusDays(4).plusHours(2),
                10, 1, 4, "APPROVED", List.of(1L), List.of(2L));
        long a4 = insertActivity(ORGANIZER_MAIN, 1, "检索·综合实践", NOW.plusDays(1), NOW.plusDays(1).plusHours(2),
                10, 1, 4, "APPROVED", List.of(1L, 2L), List.of(1L, 2L));
        long a5 = insertActivity(ORGANIZER_MAIN, 1, "检索·学术写作", NOW.plusDays(5), NOW.plusDays(5).plusHours(2),
                10, 1, 4, "APPROVED", List.of(3L), List.of(1L));
        ApiSession student = api().loggedIn("student1", PASSWORD);
        ApiSession admin = api().loggedIn("admin_main", PASSWORD);
        ApiSession eastAdmin = api().loggedIn("admin_east", PASSWORD);

        JsonNode first = student.get(
                "/api/student/recommendations/page?keyword=检索&campusId=1&sort=start&page=1&size=2").body();
        assertEquals(4, first.path("total").asInt());
        assertEquals(5, first.path("allCount").asInt());
        assertEquals(4, first.path("availableCount").asInt());
        assertEquals(2, first.path("items").size());
        assertEquals(a4, first.path("items").get(0).path("id").asLong());
        assertEquals(a1, first.path("items").get(1).path("id").asLong());
        assertEquals("测试场地 · 报告厅", first.path("items").get(0).path("location").asText());

        JsonNode second = student.get(
                "/api/student/recommendations/page?keyword=检索&campusId=1&sort=start&page=2&size=2").body();
        assertEquals(a2, second.path("items").get(0).path("id").asLong());
        assertEquals(a5, second.path("items").get(1).path("id").asLong());

        JsonNode tagged = student.get(
                "/api/student/recommendations/page?keyword=检索&tagId=2&sort=start").body();
        assertEquals(2, tagged.path("total").asInt());
        assertEquals(a4, tagged.path("items").get(0).path("id").asLong());
        assertEquals(a1, tagged.path("items").get(1).path("id").asLong());

        JsonNode campusTwo = student.get("/api/student/recommendations/page?keyword=检索&campusId=2").body();
        assertEquals(1, campusTwo.path("total").asInt());
        assertEquals(a3, campusTwo.path("items").get(0).path("id").asLong());

        JsonNode byDate = student.get(
                "/api/student/recommendations/page?keyword=检索&dateFrom=2026-12-28&dateTo=2026-12-28").body();
        assertEquals(1, byDate.path("total").asInt());
        assertEquals(a4, byDate.path("items").get(0).path("id").asLong());

        assertEquals(200, student.post("/api/student/activities/" + a1 + "/register").status());
        JsonNode mine = student.get("/api/student/recommendations/page?scope=mine").body();
        assertEquals(1, mine.path("total").asInt());
        assertEquals(a1, mine.path("items").get(0).path("id").asLong());
        assertEquals(1, mine.path("mineCount").asInt());
        assertEquals(3, mine.path("availableCount").asInt());
        JsonNode open = student.get("/api/student/recommendations/page?scope=open").body();
        assertEquals(3, open.path("total").asInt());
        assertEquals(5, student.get("/api/student/recommendations/page").body().path("total").asInt());
        assertEquals(400, student.get("/api/student/recommendations/page?sort=bad").status());
        assertEquals(400, student.get(
                "/api/student/recommendations/page?dateFrom=2026-12-29&dateTo=2026-12-28").status());

        JsonNode participationPage = student.get(
                "/api/student/participations/page?tab=confirmed&page=1&size=1").body();
        assertEquals(1, participationPage.path("total").asInt());
        assertEquals(1, participationPage.path("counts").path("confirmed").asInt());
        assertEquals(1, participationPage.path("counts").path("all").asInt());
        assertEquals(a1, participationPage.path("items").get(0).path("activityId").asLong());
        assertEquals("测试场地 · 报告厅", participationPage.path("items").get(0).path("location").asText());

        JsonNode orgPage = api().loggedIn("organizer_zhou", PASSWORD)
                .get("/api/organizer/activities/page?keyword=检索&page=1&size=2").body();
        assertEquals(4, orgPage.path("total").asInt());
        assertEquals(2, orgPage.path("items").size());
        assertEquals(4, orgPage.path("statusCounts").path("APPROVED").asInt());
        assertEquals(0, api().loggedIn("organizer_zhou", PASSWORD)
                .get("/api/organizer/activities/page?keyword=检索&status=DRAFT").body().path("total").asInt());

        JsonNode adminPage = admin.get("/api/admin/activities/page?keyword=检索&page=1&size=3").body();
        assertEquals(4, adminPage.path("total").asInt());
        assertEquals(3, adminPage.path("items").size());
        assertEquals(4, adminPage.path("statusCounts").path("APPROVED").asInt());
        assertEquals(1, eastAdmin.get("/api/admin/activities/page?keyword=检索").body().path("total").asInt());
        assertEquals(403, student.get("/api/admin/activities/page").status());
        assertEquals(403, student.get("/api/organizer/activities/page").status());
    }

    @Test
    void reminderScanIsIdempotentAndTargetsConfirmedAndWaitlistedStudents() {
        ApiSession s1 = api().loggedIn("student1", PASSWORD);
        ApiSession s2 = api().loggedIn("student2", PASSWORD);
        long activity = insertActivity(ORGANIZER_MAIN, 1, "即将开始的活动", NOW.plusHours(2), NOW.plusHours(4),
                1, 1, 4, "APPROVED", List.of(), List.of(1L));
        assertEquals("REGISTERED", s1.post("/api/student/activities/" + activity + "/register").code());
        assertEquals("WAITLISTED", s2.post("/api/student/activities/" + activity + "/waitlist").code());

        notificationService.sendDueReminders();
        notificationService.sendDueReminders();

        JsonNode s1Notes = s1.get("/api/notifications?size=20").body();
        assertEquals(1, s1Notes.path("total").asInt());
        assertEquals("ACTIVITY_STARTING_SOON", s1Notes.path("items").get(0).path("type").asText());
        JsonNode s2Notes = s2.get("/api/notifications?size=20").body();
        assertEquals(1, s2Notes.path("total").asInt());
        assertEquals("REGISTRATION_CLOSING_SOON", s2Notes.path("items").get(0).path("type").asText());
        assertTrue(s2Notes.path("items").get(0).path("body").asText().contains("即将开始的活动"));
        Integer reminders = jdbc.queryForObject(
                "SELECT COUNT(*) FROM notification WHERE dedupe_key = ?", Integer.class, "START:" + activity);
        assertEquals(1, reminders);
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    private ApiSession api() {
        return new ApiSession(port);
    }

    private Map<String, Object> activityPayload(String title, LocalDateTime start, LocalDateTime end,
                                                int capacity, List<Long> tagIds, List<Long> allowedCampuses) {
        return activityPayloadWithCampus(title, start, end, capacity, tagIds, allowedCampuses, 1L);
    }

    private Map<String, Object> activityPayloadWithCampus(String title, LocalDateTime start, LocalDateTime end,
                                                          int capacity, List<Long> tagIds,
                                                          List<Long> allowedCampuses, long campusId) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("title", title);
        payload.put("description", "这是用于端到端测试的活动说明，包含完整的参与信息。");
        payload.put("location", "主校区 · 测试报告厅");
        payload.put("contact", "测试联系人 · test@campus.example");
        payload.put("campusId", campusId);
        payload.put("startAt", API_TIME.format(start));
        payload.put("endAt", API_TIME.format(end));
        payload.put("regStartAt", API_TIME.format(NOW.minusDays(1)));
        payload.put("regEndAt", API_TIME.format(start.minusHours(1)));
        payload.put("capacity", capacity);
        payload.put("gradeMin", 1);
        payload.put("gradeMax", 4);
        payload.put("tagIds", tagIds);
        payload.put("allowedCampusIds", allowedCampuses);
        return payload;
    }

    private void insertUser(long id, String username, String role, long campusId, Integer grade, String hash) {
        jdbc.update("""
                INSERT INTO app_user (id, username, password_hash, role, campus_id, grade, enabled, created_at)
                VALUES (?, ?, ?, ?, ?, ?, 1, ?)
                """, id, username, hash, role, campusId, grade, NOW.minusDays(2));
    }

    private long insertActivity(long organizerId, long campusId, String title,
                                LocalDateTime startAt, LocalDateTime endAt, int capacity,
                                int gradeMin, int gradeMax, String status,
                                List<Long> tagIds, List<Long> allowedCampusIds) {
        Long reviewer = "APPROVED".equals(status) || "REJECTED".equals(status)
                ? (campusId == 1 ? ADMIN_MAIN : ADMIN_EAST) : null;
        LocalDateTime reviewedAt = reviewer == null ? null : NOW.minusHours(1);
        String sql = """
                INSERT INTO activity (organizer_id, campus_id, title, description, start_at, end_at,
                    reg_start_at, reg_end_at, capacity, grade_min, grade_max, status, reject_reason,
                    reviewed_by, reviewed_at, created_at, updated_at, location, contact)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """;
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement ps = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
            ps.setLong(1, organizerId);
            ps.setLong(2, campusId);
            ps.setString(3, title);
            ps.setString(4, "用于端到端测试的活动说明，时间、名额与资格条件均由测试控制。");
            ps.setObject(5, startAt);
            ps.setObject(6, endAt);
            ps.setObject(7, NOW.minusHours(1));
            ps.setObject(8, startAt.minusMinutes(1));
            ps.setInt(9, capacity);
            ps.setInt(10, gradeMin);
            ps.setInt(11, gradeMax);
            ps.setString(12, status);
            ps.setString(13, "REJECTED".equals(status) ? "测试驳回原因" : null);
            if (reviewer == null) {
                ps.setObject(14, null);
            } else {
                ps.setLong(14, reviewer);
            }
            ps.setObject(15, reviewedAt);
            ps.setObject(16, NOW.minusDays(1));
            ps.setObject(17, NOW);
            ps.setString(18, "测试场地 · 报告厅");
            ps.setString(19, "测试联系人 · test@campus.example");
            return ps;
        }, keyHolder);
        long id = keyHolder.getKey().longValue();
        for (Long tagId : tagIds) {
            jdbc.update("INSERT INTO activity_tag (activity_id, tag_id) VALUES (?, ?)", id, tagId);
        }
        for (Long allowedId : allowedCampusIds) {
            jdbc.update("INSERT INTO activity_allowed_campus (activity_id, campus_id) VALUES (?, ?)", id, allowedId);
        }
        return id;
    }

    private void setInterests(long studentId, Long... tagIds) {
        jdbc.update("DELETE FROM student_interest WHERE student_id = ?", studentId);
        for (Long tagId : tagIds) {
            jdbc.update("INSERT INTO student_interest (student_id, tag_id) VALUES (?, ?)", studentId, tagId);
        }
    }

    private void clearEnrollmentState() {
        jdbc.update("DELETE FROM operation_log");
        jdbc.update("DELETE FROM participation");
    }

    private int countConfirmed(long activityId) {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM participation WHERE activity_id = ? AND status = 'CONFIRMED'",
                Integer.class, activityId);
        return count == null ? 0 : count;
    }

    private int countStatus(long activityId, String status) {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM participation WHERE activity_id = ? AND status = ?",
                Integer.class, activityId, status);
        return count == null ? 0 : count;
    }

    private String participationStatus(long activityId, long studentId) {
        List<String> rows = jdbc.queryForList(
                "SELECT status FROM participation WHERE activity_id = ? AND student_id = ?",
                String.class, activityId, studentId);
        return rows.isEmpty() ? "NOT_REGISTERED" : rows.get(0);
    }

    private int logCount(long activityId, Long studentId, String action) {
        Integer count;
        if (studentId == null) {
            count = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM operation_log WHERE activity_id = ? AND action = ?",
                    Integer.class, activityId, action);
        } else {
            count = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM operation_log WHERE activity_id = ? AND subject_student_id = ? AND action = ?",
                    Integer.class, activityId, studentId, action);
        }
        return count == null ? 0 : count;
    }

    private static JsonNode findByTitle(JsonNode array, String title) {
        for (JsonNode node : array) {
            if (title.equals(node.path("title").asText())) {
                return node;
            }
        }
        return null;
    }

    private static boolean containsId(JsonNode array, long id) {
        for (JsonNode node : array) {
            if (node.path("id").asLong() == id) {
                return true;
            }
        }
        return false;
    }

    private static List<ApiResponse> concurrently(ExecutorService pool, int participants,
                                                  IndexedRequest request) throws Exception {
        CyclicBarrier barrier = new CyclicBarrier(participants);
        List<Future<ApiResponse>> futures = new ArrayList<>();
        for (int i = 0; i < participants; i++) {
            final int index = i;
            futures.add(pool.submit(() -> {
                barrier.await(10, TimeUnit.SECONDS);
                return request.send(index);
            }));
        }
        List<ApiResponse> responses = new ArrayList<>();
        for (Future<ApiResponse> future : futures) {
            responses.add(future.get(25, TimeUnit.SECONDS));
        }
        return responses;
    }

    @FunctionalInterface
    private interface IndexedRequest {
        ApiResponse send(int index) throws Exception;
    }
}
