package com.patienttracker.auth.web.controller;

import com.patienttracker.auth.service.UserService;
import com.patienttracker.auth.web.dto.*;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * User-account endpoints. Admin-only operations (list, get-by-id, update, delete) carry
 * {@code @PreAuthorize("hasRole('ADMIN')")}; the self-service operations ({@code /me},
 * change-password, link-profile) act on the caller resolved from the security context, so any
 * authenticated user may manage their own account.
 */
@RestController
@RequestMapping("/api/users")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;

    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    public List<UserResponseDto> findAll() {
        return userService.findAll();
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public UserResponseDto findById(@PathVariable Long id) {
        return userService.findById(id);
    }

    @GetMapping("/me")
    public UserResponseDto me(Authentication auth) {
        return userService.findByEmail(auth.getName());
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public UserResponseDto update(@PathVariable Long id, @RequestBody UpdateUserRequestDto dto) {
        return userService.update(id, dto);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        userService.delete(id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/me/change-password")
    public ResponseEntity<Map<String, String>> changePassword(
            Authentication auth,
            @Valid @RequestBody ChangePasswordRequestDto dto) {
        userService.changePassword(auth.getName(), dto.oldPassword(), dto.newPassword());
        return ResponseEntity.ok(Map.of("message", "Password changed"));
    }

    @PatchMapping("/me/link-profile")
    public UserResponseDto linkProfile(Authentication auth, @RequestBody LinkProfileRequestDto dto) {
        return userService.linkProfile(auth.getName(), dto);
    }
}
