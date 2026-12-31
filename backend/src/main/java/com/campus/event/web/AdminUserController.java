package com.campus.event.web;

import com.campus.event.dto.Requests;
import com.campus.event.dto.Views;
import com.campus.event.security.UserPrincipal;
import com.campus.event.service.UserAccountService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/admin/users")
public class AdminUserController {

    private final UserAccountService userAccountService;

    public AdminUserController(UserAccountService userAccountService) {
        this.userAccountService = userAccountService;
    }

    @GetMapping
    public List<Views.ManagedUserView> list(@AuthenticationPrincipal UserPrincipal actor,
                                            @RequestParam(required = false) String keyword,
                                            @RequestParam(required = false) String role,
                                            @RequestParam(required = false) Boolean enabled) {
        return userAccountService.listUsers(actor, keyword, role, enabled);
    }

    @PostMapping
    public ResponseEntity<Views.ManagedUserView> create(@AuthenticationPrincipal UserPrincipal actor,
                                                        @RequestBody Requests.CreateUserRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(userAccountService.createUser(actor, request));
    }

    @PutMapping("/{id}")
    public Views.ManagedUserView update(@AuthenticationPrincipal UserPrincipal actor, @PathVariable long id,
                                        @RequestBody Requests.UpdateUserRequest request) {
        return userAccountService.updateUser(actor, id, request);
    }

    @PostMapping("/{id}/reset-password")
    public Map<String, String> resetPassword(@AuthenticationPrincipal UserPrincipal actor, @PathVariable long id,
                                             @RequestBody Requests.ResetPasswordRequest request) {
        userAccountService.resetPassword(actor, id, request);
        return Map.of("message", "口令已重置");
    }
}
