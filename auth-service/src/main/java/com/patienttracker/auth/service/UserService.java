package com.patienttracker.auth.service;

import com.patienttracker.auth.domain.UserAccount;
import com.patienttracker.auth.repository.UserRepository;
import com.patienttracker.auth.web.dto.LinkProfileRequestDto;
import com.patienttracker.auth.web.dto.UpdateUserRequestDto;
import com.patienttracker.auth.web.dto.UserResponseDto;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.List;

/**
 * User account management (separate from the login/token flow in {@code AuthService}): admin
 * listing/editing/deletion, self-service password change, and linking a login to its
 * doctor/patient profile id. Accounts are always returned as {@link UserResponseDto} so the
 * password hash never leaves this service.
 */
@Service
@RequiredArgsConstructor
public class UserService {

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;

    public List<UserResponseDto> findAll() {
        return users.findAll().stream().map(this::toDto).toList();
    }

    public UserResponseDto findById(Long id) {
        return toDto(getOrThrow(id));
    }

    public UserResponseDto findByEmail(String email) {
        return toDto(users.findByEmail(email)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found")));
    }

    public UserResponseDto update(Long id, UpdateUserRequestDto dto) {
        UserAccount u = getOrThrow(id);
        if (dto.role()   != null) u.setRole(dto.role().toUpperCase());
        if (dto.status() != null) u.setStatus(dto.status().toUpperCase());
        if (dto.locked() != null) u.setLocked(dto.locked());
        if (dto.doctorId()  != null) u.setDoctorId(dto.doctorId());
        if (dto.patientId() != null) u.setPatientId(dto.patientId());
        return toDto(users.save(u));
    }

    public void delete(Long id) {
        users.deleteById(id);
    }

    public void changePassword(String email, String oldPassword, String newPassword) {
        UserAccount u = users.findByEmail(email)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
        // Require the current password before allowing a change, even for an authenticated user.
        if (!passwordEncoder.matches(oldPassword, u.getPasswordHash())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Old password is incorrect");
        }
        u.setPasswordHash(passwordEncoder.encode(newPassword));
        u.setPasswordChangedAt(LocalDateTime.now());
        users.save(u);
    }

    public UserResponseDto linkProfile(String email, LinkProfileRequestDto dto) {
        UserAccount u = users.findByEmail(email)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
        if (dto.doctorId()  != null) u.setDoctorId(dto.doctorId());
        if (dto.patientId() != null) u.setPatientId(dto.patientId());
        return toDto(users.save(u));
    }

    private UserAccount getOrThrow(Long id) {
        return users.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
    }

    private UserResponseDto toDto(UserAccount u) {
        return new UserResponseDto(u.getId(), u.getEmail(), u.getRole(), u.getStatus(),
                u.isLocked(), u.getDoctorId(), u.getPatientId());
    }
}
