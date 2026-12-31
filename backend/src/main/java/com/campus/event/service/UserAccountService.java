package com.campus.event.service;

import com.campus.event.common.ApiException;
import com.campus.event.domain.AppUser;
import com.campus.event.domain.Enums.Role;
import com.campus.event.dto.Requests;
import com.campus.event.dto.Views;
import com.campus.event.repository.UserRepository;
import com.campus.event.security.UserPrincipal;
import com.campus.event.security.UserSessionService;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Account maintenance performed by a campus administrator (students and organizers
 * of the same campus only) plus self-service password changes for every role.
 * Administrator accounts, role changes and cross-campus moves are deliberately
 * excluded from this service.
 */
@Service
public class UserAccountService {

    private static final Pattern USERNAME_PATTERN = Pattern.compile("^[A-Za-z0-9_]{3,50}$");
    private static final int PASSWORD_MIN_LENGTH = 8;
    private static final int PASSWORD_MAX_LENGTH = 64;
    private static final int BCRYPT_MAX_BYTES = 72;

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final UserSessionService userSessionService;
    private final Clock clock;

    public UserAccountService(UserRepository userRepository, PasswordEncoder passwordEncoder,
                              UserSessionService userSessionService, Clock clock) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.userSessionService = userSessionService;
        this.clock = clock;
    }

    public List<Views.ManagedUserView> listUsers(UserPrincipal actor, String keyword, String roleFilter,
                                                  Boolean enabled) {
        Role role = parseRoleFilter(roleFilter);
        String normalizedKeyword = keyword == null ? "" : keyword.trim();
        if (normalizedKeyword.length() > 50) {
            throw ApiException.badRequest("KEYWORD_TOO_LONG", "搜索关键词不能超过50个字符");
        }
        return userRepository.findManagedByCampus(actor.getCampusId(), normalizedKeyword, role, enabled);
    }

    @Transactional
    public Views.ManagedUserView createUser(UserPrincipal actor, Requests.CreateUserRequest request) {
        if (request == null) {
            throw ApiException.badRequest("BAD_REQUEST", "请填写账号信息");
        }
        String username = normalizeUsername(request.username());
        Role role = parseCreatableRole(request.role());
        Integer grade = normalizeGrade(role, request.grade());
        validatePassword(request.password(), "口令");
        if (userRepository.usernameExists(username, null)) {
            throw usernameTaken();
        }
        long id;
        try {
            id = userRepository.insertUser(username, passwordEncoder.encode(request.password()), role,
                    actor.getCampusId(), grade, now());
        } catch (DuplicateKeyException ex) {
            throw usernameTaken();
        }
        return userRepository.findManagedById(id)
                .orElseThrow(() -> new IllegalStateException("Created user could not be loaded: " + id));
    }

    @Transactional
    public Views.ManagedUserView updateUser(UserPrincipal actor, long id, Requests.UpdateUserRequest request) {
        if (request == null) {
            throw ApiException.badRequest("BAD_REQUEST", "请填写账号信息");
        }
        AppUser target = userRepository.findByIdForUpdate(id).orElseThrow(UserAccountService::userNotFound);
        ensureManageable(actor, target);
        String username = normalizeUsername(request.username());
        Integer grade = normalizeGrade(target.role(), request.grade());
        if (request.enabled() == null) {
            throw ApiException.badRequest("INVALID_ENABLED", "请指定账号启用状态");
        }
        if (userRepository.usernameExists(username, id)) {
            throw usernameTaken();
        }
        try {
            userRepository.updateAccount(id, username, grade, request.enabled());
        } catch (DuplicateKeyException ex) {
            throw usernameTaken();
        }
        if (target.enabled() && !request.enabled()) {
            userSessionService.expireAllSessions(id);
        }
        return userRepository.findManagedById(id).orElseThrow(UserAccountService::userNotFound);
    }

    @Transactional
    public void resetPassword(UserPrincipal actor, long id, Requests.ResetPasswordRequest request) {
        AppUser target = userRepository.findByIdForUpdate(id).orElseThrow(UserAccountService::userNotFound);
        ensureManageable(actor, target);
        String password = request == null ? null : request.password();
        validatePassword(password, "新口令");
        userRepository.updatePasswordHash(id, passwordEncoder.encode(password));
        userSessionService.expireAllSessions(id);
    }

    @Transactional
    public void changeOwnPassword(UserPrincipal actor, Requests.ChangePasswordRequest request,
                                  String currentSessionId) {
        if (request == null) {
            throw ApiException.badRequest("BAD_REQUEST", "请填写当前口令与新口令");
        }
        AppUser user = userRepository.findById(actor.getId())
                .orElseThrow(() -> ApiException.unauthorized("UNAUTHORIZED", "用户不存在"));
        if (request.currentPassword() == null
                || !passwordEncoder.matches(request.currentPassword(), user.passwordHash())) {
            throw ApiException.badRequest("CURRENT_PASSWORD_WRONG", "当前口令不正确");
        }
        validatePassword(request.newPassword(), "新口令");
        if (passwordEncoder.matches(request.newPassword(), user.passwordHash())) {
            throw ApiException.badRequest("PASSWORD_UNCHANGED", "新口令不能与当前口令相同");
        }
        userRepository.updatePasswordHash(user.id(), passwordEncoder.encode(request.newPassword()));
        userSessionService.expireOtherSessions(user.id(), currentSessionId);
    }

    private static void ensureManageable(UserPrincipal actor, AppUser target) {
        if (target.role() == Role.CAMPUS_ADMIN) {
            throw ApiException.forbidden("USER_NOT_MANAGEABLE", "管理员账号不能在此处管理");
        }
        if (target.campusId() != actor.getCampusId()) {
            throw ApiException.forbidden("CROSS_CAMPUS_USER", "只能管理本校区账号");
        }
    }

    private static String normalizeUsername(String raw) {
        String username = raw == null ? "" : raw.trim();
        if (!USERNAME_PATTERN.matcher(username).matches()) {
            throw ApiException.badRequest("INVALID_USERNAME", "账号需为3至50位字母、数字或下划线");
        }
        return username;
    }

    private static Role parseCreatableRole(String raw) {
        if (raw == null || raw.isBlank()) {
            throw ApiException.badRequest("INVALID_ROLE", "请选择账号角色");
        }
        Role role = parseRole(raw, "INVALID_ROLE", "账号角色不合法");
        if (role == Role.CAMPUS_ADMIN) {
            throw ApiException.forbidden("ROLE_NOT_ALLOWED", "不能创建管理员账号");
        }
        return role;
    }

    private static Role parseRoleFilter(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        Role role = parseRole(raw, "INVALID_ROLE_FILTER", "账号角色筛选值不合法");
        if (role == Role.CAMPUS_ADMIN) {
            throw ApiException.badRequest("INVALID_ROLE_FILTER", "账号角色筛选值不合法");
        }
        return role;
    }

    private static Role parseRole(String raw, String code, String message) {
        try {
            return Role.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw ApiException.badRequest(code, message);
        }
    }

    private static Integer normalizeGrade(Role role, Integer grade) {
        if (role == Role.STUDENT) {
            if (grade == null || grade < 1 || grade > 4) {
                throw ApiException.badRequest("INVALID_GRADE", "学生账号必须填写1至4年级");
            }
            return grade;
        }
        if (grade != null) {
            throw ApiException.badRequest("INVALID_GRADE", "主办方账号不需要填写年级");
        }
        return null;
    }

    private static void validatePassword(String password, String label) {
        if (password == null || password.length() < PASSWORD_MIN_LENGTH || password.length() > PASSWORD_MAX_LENGTH) {
            throw ApiException.badRequest("INVALID_PASSWORD", label + "长度需为8至64个字符");
        }
        if (password.getBytes(StandardCharsets.UTF_8).length > BCRYPT_MAX_BYTES) {
            throw ApiException.badRequest("INVALID_PASSWORD", label + "过长，编码后不能超过72字节");
        }
    }

    private static ApiException usernameTaken() {
        return ApiException.conflict("USERNAME_TAKEN", "该账号名已被使用");
    }

    private static ApiException userNotFound() {
        return ApiException.notFound("USER_NOT_FOUND", "账号不存在");
    }

    private LocalDateTime now() {
        return LocalDateTime.now(clock).withNano(0);
    }
}
