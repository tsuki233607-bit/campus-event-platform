package com.campus.event.web;

import com.campus.event.common.ApiException;
import com.campus.event.domain.AppUser;
import com.campus.event.dto.Requests;
import com.campus.event.dto.Views;
import com.campus.event.repository.UserRepository;
import com.campus.event.security.UserPrincipal;
import com.campus.event.service.UserAccountService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.session.SessionAuthenticationStrategy;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthenticationManager authenticationManager;
    private final SecurityContextRepository securityContextRepository;
    private final CsrfTokenRepository csrfTokenRepository;
    private final UserRepository userRepository;
    private final SessionAuthenticationStrategy sessionAuthenticationStrategy;
    private final UserAccountService userAccountService;

    public AuthController(AuthenticationManager authenticationManager,
                          SecurityContextRepository securityContextRepository,
                          CsrfTokenRepository csrfTokenRepository,
                          UserRepository userRepository,
                          SessionAuthenticationStrategy sessionAuthenticationStrategy,
                          UserAccountService userAccountService) {
        this.authenticationManager = authenticationManager;
        this.securityContextRepository = securityContextRepository;
        this.csrfTokenRepository = csrfTokenRepository;
        this.userRepository = userRepository;
        this.sessionAuthenticationStrategy = sessionAuthenticationStrategy;
        this.userAccountService = userAccountService;
    }

    @GetMapping("/csrf")
    public Map<String, String> csrf(HttpServletRequest request, HttpServletResponse response, CsrfToken token) {
        csrfTokenRepository.saveToken(token, request, response);
        Map<String, String> body = new LinkedHashMap<>();
        body.put("headerName", token.getHeaderName());
        body.put("parameterName", token.getParameterName());
        body.put("token", token.getToken());
        return body;
    }

    @PostMapping("/login")
    public Views.AuthView login(@Valid @RequestBody Requests.LoginRequest request,
                                HttpServletRequest httpRequest, HttpServletResponse response) {
        Authentication authentication;
        try {
            authentication = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(request.username().trim(), request.password()));
        } catch (DisabledException ex) {
            throw ApiException.forbidden("ACCOUNT_DISABLED", "账号已停用，请联系管理员");
        } catch (BadCredentialsException ex) {
            throw ApiException.unauthorized("INVALID_CREDENTIALS", "用户名或密码错误");
        } catch (AuthenticationException ex) {
            throw ApiException.unauthorized("LOGIN_FAILED", "登录失败，请检查账号信息");
        }

        UserPrincipal principal = (UserPrincipal) authentication.getPrincipal();
        if (!principal.isEnabled()) {
            throw ApiException.forbidden("ACCOUNT_DISABLED", "账号已停用，请联系管理员");
        }
        // Create/rotate the session first, register it in the session registry, then
        // persist the authentication so an administrator can expire it later.
        httpRequest.getSession(true);
        sessionAuthenticationStrategy.onAuthentication(authentication, httpRequest, response);
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);
        securityContextRepository.saveContext(context, httpRequest, response);
        return toView(userRepository.findById(principal.getId())
                .orElseThrow(() -> ApiException.unauthorized("UNAUTHORIZED", "用户不存在")));
    }

    @PostMapping("/logout")
    public ResponseEntity<Map<String, String>> logout(HttpServletRequest request, HttpServletResponse response) {
        new SecurityContextLogoutHandler().logout(request, response, SecurityContextHolder.getContext().getAuthentication());
        return ResponseEntity.ok(Map.of("message", "已退出登录"));
    }

    @GetMapping("/me")
    public Views.AuthView me(@AuthenticationPrincipal UserPrincipal principal) {
        return toView(userRepository.findById(principal.getId())
                .orElseThrow(() -> ApiException.unauthorized("UNAUTHORIZED", "用户不存在")));
    }

    @PostMapping("/change-password")
    public ResponseEntity<Map<String, String>> changePassword(@AuthenticationPrincipal UserPrincipal principal,
                                                              @RequestBody Requests.ChangePasswordRequest request,
                                                              HttpServletRequest httpRequest) {
        HttpSession session = httpRequest.getSession(false);
        userAccountService.changeOwnPassword(principal, request, session == null ? null : session.getId());
        return ResponseEntity.ok(Map.of("message", "口令已修改"));
    }

    private static Views.AuthView toView(AppUser user) {
        return new Views.AuthView(user.id(), user.username(), user.role(), user.campusId(),
                user.campusName(), user.grade());
    }
}
