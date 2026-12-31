package com.campus.event.config;

import com.campus.event.CampusEventApplication;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.sql.PreparedStatement;
import java.sql.Statement;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Inserts an idempotent, fictional demonstration data set only when the
 * database has no campuses yet. Never overwrites existing business data.
 */
@Component
public class DemoDataSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoDataSeeder.class);

    private final JdbcTemplate jdbc;
    private final PasswordEncoder passwordEncoder;
    private final TransactionTemplate transactionTemplate;
    private final Clock clock;
    private final boolean enabled;
    private final String configuredPassword;

    public DemoDataSeeder(JdbcTemplate jdbc, PasswordEncoder passwordEncoder,
                          PlatformTransactionManager transactionManager, Clock clock,
                          @Value("${app.seed.enabled:true}") boolean enabled,
                          @Value("${app.seed.demo-password:}") String configuredPassword) {
        this.jdbc = jdbc;
        this.passwordEncoder = passwordEncoder;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        this.clock = clock;
        this.enabled = enabled;
        this.configuredPassword = configuredPassword;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!enabled) {
            return;
        }
        Integer campusCount = jdbc.queryForObject("SELECT COUNT(*) FROM campus", Integer.class);
        if (campusCount != null && campusCount > 0) {
            log.info("数据库中已有基础数据，跳过演示数据初始化。");
            return;
        }
        String password;
        boolean generated;
        if (configuredPassword != null && !configuredPassword.isBlank()) {
            if (configuredPassword.length() < 8) {
                throw new IllegalStateException("APP_DEMO_PASSWORD 至少需要8个字符");
            }
            password = configuredPassword;
            generated = false;
        } else {
            password = "Aa1!" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
            generated = true;
        }

        transactionTemplate.executeWithoutResult(status -> seed(password));
        if (generated) {
            log.warn("""

                    ================================================================
                    已生成一次性演示口令（未配置 APP_DEMO_PASSWORD 时只在本条日志出现）
                    演示账号：student1/student2/student3/student4/student5
                              organizer_zhou/organizer_lin
                              admin_main/admin_east
                    统一初始口令：{}
                    请立即保存；正式演示前建议用 APP_DEMO_PASSWORD 重新初始化。
                    ================================================================
                    """, password);
        } else {
            log.info("演示数据已初始化，账号口令取自 APP_DEMO_PASSWORD。");
        }
    }

    private void seed(String rawPassword) {
        LocalDateTime now = LocalDateTime.now(clock).withNano(0).withSecond(0);
        String passwordHash = passwordEncoder.encode(rawPassword);

        long mainId = insert("INSERT INTO campus (code, name) VALUES (?, ?)", "MAIN", "主校区");
        long eastId = insert("INSERT INTO campus (code, name) VALUES (?, ?)", "EAST", "东校区");
        Map<String, Long> campusIds = Map.of("MAIN", mainId, "EAST", eastId);

        Map<String, Long> tagIds = new LinkedHashMap<>();
        for (String tag : List.of("编程", "人工智能", "学术", "音乐", "运动", "志愿", "艺术", "创业")) {
            tagIds.put(tag, insert("INSERT INTO interest_tag (name) VALUES (?)", tag));
        }

        Map<String, Long> users = new LinkedHashMap<>();
        users.put("admin_main", insertUser("admin_main", "CAMPUS_ADMIN", mainId, null, passwordHash, now));
        users.put("admin_east", insertUser("admin_east", "CAMPUS_ADMIN", eastId, null, passwordHash, now));
        users.put("organizer_zhou", insertUser("organizer_zhou", "ORGANIZER", mainId, null, passwordHash, now));
        users.put("organizer_lin", insertUser("organizer_lin", "ORGANIZER", eastId, null, passwordHash, now));
        users.put("student1", insertUser("student1", "STUDENT", mainId, 2, passwordHash, now));
        users.put("student2", insertUser("student2", "STUDENT", mainId, 2, passwordHash, now));
        users.put("student3", insertUser("student3", "STUDENT", mainId, 1, passwordHash, now));
        users.put("student4", insertUser("student4", "STUDENT", eastId, 2, passwordHash, now));
        users.put("student5", insertUser("student5", "STUDENT", mainId, 3, passwordHash, now));

        Map<String, List<String>> interestMap = new LinkedHashMap<>();
        interestMap.put("student1", List.of("编程", "人工智能", "学术"));
        interestMap.put("student2", List.of("音乐", "运动"));
        interestMap.put("student3", List.of("编程", "志愿"));
        interestMap.put("student4", List.of("人工智能", "学术"));
        interestMap.put("student5", List.of("学术", "志愿"));
        for (Map.Entry<String, List<String>> entry : interestMap.entrySet()) {
            for (String tag : entry.getValue()) {
                jdbc.update("INSERT INTO student_interest (student_id, tag_id) VALUES (?, ?)",
                        users.get(entry.getKey()), tagIds.get(tag));
            }
        }

        // Concrete free-time intervals. student1 is broadly free, student2 only in
        // the evening, student3 in the afternoon/evening; this makes scores differ.
        LocalDate today = now.toLocalDate();
        seedAvailability(users.get("student1"), today, 8, 22);
        seedAvailability(users.get("student2"), today, 19, 22);
        seedAvailability(users.get("student3"), today, 13, 22);
        seedAvailability(users.get("student4"), today, 8, 22);
        seedAvailability(users.get("student5"), today, 19, 22);

        LocalDateTime regStart = now.minusHours(2);
        List<String> mainBoth = List.of("MAIN", "EAST");
        List<String> eastOnly = List.of("EAST");
        List<String> mainOnly = List.of("MAIN");

        LocalDateTime aiStart = today.plusDays(3).atTime(19, 0);
        long aiId = insertActivity(users.get("organizer_zhou"), mainId, "AI 应用实践讲座",
                "邀请一线工程师分享大模型在真实产品中的落地案例。从提示设计、知识库到效果评估，带你把课堂上的兴趣变成可动手的项目思路。",
                "主校区 · 图书馆报告厅", "周老师 · 校内邮箱 zhou@campus.example",
                aiStart, aiStart.plusMinutes(90), regStart, aiStart.minusHours(2), 3, 1, 4,
                "APPROVED", null, users.get("admin_main"), List.of("编程", "人工智能"), mainBoth, tagIds, campusIds, now);
        seedReviews(aiId, users.get("organizer_zhou"), users.get("admin_main"), "APPROVED", null, now);

        LocalDateTime musicStart = today.plusDays(4).atTime(19, 0);
        long musicId = insertActivity(users.get("organizer_zhou"), mainId, "校园音乐夜",
                "在晚风里听一场属于同学们的音乐会。乐队、民谣与即兴合唱轮番登场，带上你的好心情，也欢迎带着乐器来加入。",
                "主校区 · 大学生活动中心剧场", "周老师 · 校内邮箱 zhou@campus.example",
                musicStart, musicStart.plusHours(2), regStart, musicStart.minusHours(2), 30, 1, 4,
                "APPROVED", null, users.get("admin_main"), List.of("音乐", "运动"), mainBoth, tagIds, campusIds, now);
        seedReviews(musicId, users.get("organizer_zhou"), users.get("admin_main"), "APPROVED", null, now);

        LocalDateTime volunteerStart = today.plusDays(5).atTime(14, 0);
        long volunteerId = insertActivity(users.get("organizer_lin"), eastId, "志愿服务工作坊",
                "围绕社区陪伴与公益项目设计开展体验式培训，完成工作坊的同学将获得校园志愿服务时长记录。",
                "东校区 · 学生活动中心 201", "林老师 · 校内邮箱 lin@campus.example",
                volunteerStart, volunteerStart.plusHours(2), regStart, volunteerStart.minusHours(2), 20, 1, 4,
                "APPROVED", null, users.get("admin_east"), List.of("志愿"), eastOnly, tagIds, campusIds, now);
        seedReviews(volunteerId, users.get("organizer_lin"), users.get("admin_east"), "APPROVED", null, now);

        LocalDateTime contestStart = today.plusDays(5).atTime(14, 0);
        long contestId = insertActivity(users.get("organizer_zhou"), mainId, "算法竞赛校内选拔",
                "个人赛，现场完成三道算法与数据结构题目。名额仅 1 席，提交成功即锁定资格，适合作为现场演示“最后一席”的活动。",
                "主校区 · 信息楼机房 305", "周老师 · 校内邮箱 zhou@campus.example",
                contestStart, contestStart.plusHours(2), regStart, contestStart.minusHours(2), 1, 1, 4,
                "APPROVED", null, users.get("admin_main"), List.of("编程", "人工智能"), mainBoth, tagIds, campusIds, now);
        seedReviews(contestId, users.get("organizer_zhou"), users.get("admin_main"), "APPROVED", null, now);

        LocalDateTime robotStart = today.plusDays(5).atTime(14, 30);
        long robotId = insertActivity(users.get("organizer_zhou"), mainId, "机器人创新沙龙",
                "从机械结构、传感器到控制程序，和跨专业同学一起拆解一台教育机器人。本场与算法竞赛时间重叠，可用于验证时间冲突规则。",
                "主校区 · 工程训练中心 108", "周老师 · 校内邮箱 zhou@campus.example",
                robotStart, robotStart.plusHours(2), regStart, robotStart.minusHours(2), 25, 1, 4,
                "APPROVED", null, users.get("admin_main"), List.of("编程", "学术"), mainBoth, tagIds, campusIds, now);
        seedReviews(robotId, users.get("organizer_zhou"), users.get("admin_main"), "APPROVED", null, now);

        LocalDateTime researchStart = today.plusDays(6).atTime(19, 0);
        long researchId = insertActivity(users.get("organizer_zhou"), mainId, "研究生科研经验分享",
                "高年级学长学姐分享选题、文献阅读与科研竞赛经历。仅限大三、大四报名：大二同学可能获得较高推荐分，但报名仍会被后端拒绝。",
                "主校区 · 图书馆报告厅", "周老师 · 校内邮箱 zhou@campus.example",
                researchStart, researchStart.plusMinutes(90), regStart, researchStart.minusHours(2), 50, 3, 4,
                "APPROVED", null, users.get("admin_main"), List.of("人工智能", "学术"), mainBoth, tagIds, campusIds, now);
        seedReviews(researchId, users.get("organizer_zhou"), users.get("admin_main"), "APPROVED", null, now);

        LocalDateTime pitchStart = today.plusDays(7).atTime(14, 0);
        long pitchId = insertActivity(users.get("organizer_zhou"), mainId, "创业项目路演",
                "面向有校园创业想法的团队开放路演舞台。每个团队 5 分钟展示、3 分钟评委交流。此活动处于待审核状态，可供校区管理员现场审核。",
                "主校区 · 创新创业中心路演厅", "周老师 · 校内邮箱 zhou@campus.example",
                pitchStart, pitchStart.plusHours(2), regStart, pitchStart.minusHours(2), 40, 1, 4,
                "PENDING", null, null, List.of("创业", "学术"), mainBoth, tagIds, campusIds, now);
        jdbc.update("INSERT INTO activity_review (activity_id, actor_id, action, reason, created_at) VALUES (?, ?, ?, ?, ?)",
                pitchId, users.get("organizer_zhou"), "SUBMIT", null, now.minusMinutes(15));

        LocalDateTime photoStart = today.plusDays(8).atTime(10, 0);
        insertActivity(users.get("organizer_zhou"), mainId, "春季校园摄影展",
                "用镜头记录校园四季与青春瞬间。草稿状态，可在此体验修改保存、提交审核的完整流程。",
                "主校区 · 美术馆一层展厅", "周老师 · 校内邮箱 zhou@campus.example",
                photoStart, photoStart.plusHours(7), regStart, photoStart.minusHours(2), 100, 1, 4,
                "DRAFT", null, null, List.of("艺术"), mainBoth, tagIds, campusIds, now);

        LocalDateTime tripStart = today.plusDays(9).atTime(9, 0);
        long tripId = insertActivity(users.get("organizer_zhou"), mainId, "校外研学参访",
                "走进城市创新企业，了解真实业务场景。活动暂被驳回，可修改说明与时间后重新提交审核。",
                "主校区东门集合（统一乘车）", "周老师 · 校内邮箱 zhou@campus.example",
                tripStart, tripStart.plusHours(3), regStart, tripStart.minusHours(2), 20, 1, 4,
                "REJECTED", "请补充交通与安全预案说明后重新提交。", users.get("admin_main"),
                List.of("学术"), mainBoth, tagIds, campusIds, now);
        jdbc.update("INSERT INTO activity_review (activity_id, actor_id, action, reason, created_at) VALUES (?, ?, ?, ?, ?)",
                tripId, users.get("organizer_zhou"), "SUBMIT", null, now.minusHours(3));
        jdbc.update("INSERT INTO activity_review (activity_id, actor_id, action, reason, created_at) VALUES (?, ?, ?, ?, ?)",
                tripId, users.get("admin_main"), "REJECT", "请补充交通与安全预案说明后重新提交。", now.minusHours(1));

        log.info("已写入演示数据：{}个校区、{}名学生、{}个活动。", 2, 5, 9);
    }

    private long insertUser(String username, String role, long campusId, Integer grade,
                            String passwordHash, LocalDateTime now) {
        return insert("""
                INSERT INTO app_user (username, password_hash, role, campus_id, grade, enabled, created_at)
                VALUES (?, ?, ?, ?, ?, 1, ?)
                """, username, passwordHash, role, campusId, grade, now);
    }

    private void seedAvailability(long studentId, LocalDate today, int startHour, int endHour) {
        List<Object[]> args = new ArrayList<>();
        for (int offset = 0; offset <= 10; offset++) {
            LocalDate day = today.plusDays(offset);
            args.add(new Object[]{studentId, day.atTime(startHour, 0), day.atTime(endHour, 0)});
        }
        jdbc.batchUpdate("INSERT INTO availability (student_id, start_at, end_at) VALUES (?, ?, ?)", args);
    }

    private long insertActivity(long organizerId, long campusId, String title, String description,
                                String location, String contact,
                                LocalDateTime startAt, LocalDateTime endAt,
                                LocalDateTime regStartAt, LocalDateTime regEndAt,
                                int capacity, int gradeMin, int gradeMax, String status, String rejectReason,
                                Long reviewerId, List<String> tags, List<String> allowedCampusCodes,
                                Map<String, Long> tagIds, Map<String, Long> campusIds, LocalDateTime now) {
        LocalDateTime createdAt = now.minusDays(1);
        LocalDateTime reviewedAt = reviewerId == null ? null : createdAt.plusHours(3);
        long id = insert("""
                INSERT INTO activity (organizer_id, campus_id, title, description, start_at, end_at,
                    reg_start_at, reg_end_at, capacity, grade_min, grade_max, status, reject_reason,
                    reviewed_by, reviewed_at, created_at, updated_at, location, contact)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, organizerId, campusId, title, description, startAt, endAt, regStartAt, regEndAt,
                capacity, gradeMin, gradeMax, status, rejectReason, reviewerId, reviewedAt, createdAt, now,
                location, contact);
        for (String tag : tags) {
            jdbc.update("INSERT INTO activity_tag (activity_id, tag_id) VALUES (?, ?)", id, tagIds.get(tag));
        }
        for (String code : allowedCampusCodes) {
            jdbc.update("INSERT INTO activity_allowed_campus (activity_id, campus_id) VALUES (?, ?)",
                    id, campusIds.get(code));
        }
        return id;
    }

    private void seedReviews(long activityId, long organizerId, long reviewerId, String finalStatus,
                             String reason, LocalDateTime now) {
        jdbc.update("INSERT INTO activity_review (activity_id, actor_id, action, reason, created_at) VALUES (?, ?, ?, ?, ?)",
                activityId, organizerId, "SUBMIT", null, now.minusDays(2));
        if ("APPROVED".equals(finalStatus)) {
            jdbc.update("INSERT INTO activity_review (activity_id, actor_id, action, reason, created_at) VALUES (?, ?, ?, ?, ?)",
                    activityId, reviewerId, "APPROVE", null, now.minusDays(1));
        } else if ("REJECTED".equals(finalStatus)) {
            jdbc.update("INSERT INTO activity_review (activity_id, actor_id, action, reason, created_at) VALUES (?, ?, ?, ?, ?)",
                    activityId, reviewerId, "REJECT", reason, now.minusHours(1));
        }
    }

    private long insert(String sql, Object... args) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement ps = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
            for (int i = 0; i < args.length; i++) {
                ps.setObject(i + 1, args[i]);
            }
            return ps;
        }, keyHolder);
        return keyHolder.getKey().longValue();
    }
}
