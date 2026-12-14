package com.locator.identity.service;

import com.locator.common.error.LocatorException;
import com.locator.identity.domain.entity.RefreshTokenEntity;
import com.locator.identity.domain.entity.UserEntity;
import com.locator.identity.domain.model.UserRole;
import com.locator.identity.dto.request.LoginRequest;
import com.locator.identity.dto.request.RefreshTokenRequest;
import com.locator.identity.dto.request.RegisterRequest;
import com.locator.identity.mapper.UserMapper;
import com.locator.identity.repository.RefreshTokenRepository;
import com.locator.identity.repository.UserRepository;
import com.locator.identity.security.JwtProperties;
import com.locator.identity.security.JwtTokenService;
import com.locator.identity.security.SecurityProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceUnitTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private RefreshTokenRepository refreshTokenRepository;
    @Mock
    private JwtTokenService jwtTokenService;

    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder(4);
    private final Instant fixedNow = Instant.parse("2026-12-14T12:00:00Z");
    private AuthService authService;

    @BeforeEach
    void setUp() {
        JwtProperties jwtProperties = new JwtProperties("locator-identity", "k1", 900, 604800, "p", "pub");
        SecurityProperties securityProperties = new SecurityProperties(false);
        authService = new AuthService(
                userRepository,
                refreshTokenRepository,
                passwordEncoder,
                jwtTokenService,
                jwtProperties,
                securityProperties,
                new UserMapper(),
                Clock.fixed(fixedNow, ZoneOffset.UTC)
        );
    }

    @Test
    void hashesPasswordOnRegistrationAndStoresHashedRefreshToken() {
        RegisterRequest req = new RegisterRequest(
                "Kavya", "Kavya@Example.com", "+919876543210", "StrongPass123!", UserRole.CUSTOMER, "kn");
        when(userRepository.existsByEmailIgnoreCase("kavya@example.com")).thenReturn(false);
        when(userRepository.existsByPhone("+919876543210")).thenReturn(false);
        when(userRepository.save(any(UserEntity.class))).thenAnswer(inv -> inv.getArgument(0));
        when(jwtTokenService.generateAccessToken(any())).thenReturn("jwt-token");
        when(refreshTokenRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        var response = authService.register(req);

        ArgumentCaptor<UserEntity> userCaptor = ArgumentCaptor.forClass(UserEntity.class);
        verify(userRepository).save(userCaptor.capture());
        UserEntity savedUser = userCaptor.getValue();
        assertThat(savedUser.getEmail()).isEqualTo("kavya@example.com");
        assertThat(savedUser.getPasswordHash()).isNotEqualTo("StrongPass123!");
        assertThat(passwordEncoder.matches("StrongPass123!", savedUser.getPasswordHash())).isTrue();

        ArgumentCaptor<RefreshTokenEntity> rtCaptor = ArgumentCaptor.forClass(RefreshTokenEntity.class);
        verify(refreshTokenRepository).save(rtCaptor.capture());
        assertThat(rtCaptor.getValue().getTokenHash()).isEqualTo(AuthService.sha256Hex(response.refreshToken()));
        assertThat(rtCaptor.getValue().getTokenHash()).isNotEqualTo(response.refreshToken());
    }

    @Test
    void rejectsWrongPasswordOnLogin() {
        UserEntity user = new UserEntity(
                UUID.randomUUID(),
                "Vikram",
                "vikram@example.com",
                null,
                passwordEncoder.encode("CorrectPass1!"),
                UserRole.CUSTOMER,
                "en"
        );
        when(userRepository.findByEmailIgnoreCase("vikram@example.com")).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> authService.login(new LoginRequest("vikram@example.com", "WrongPass")))
                .isInstanceOf(LocatorException.class)
                .hasMessage("Invalid email or password");
    }

    @Test
    void revokesAllActiveTokensWhenRevokedRefreshTokenIsReused() {
        UUID userId = UUID.randomUUID();
        String rawToken = "reused-refresh-token";
        RefreshTokenEntity revoked = new RefreshTokenEntity(
                UUID.randomUUID(),
                userId,
                AuthService.sha256Hex(rawToken),
                fixedNow.plusSeconds(3600)
        );
        revoked.revoke(fixedNow.minusSeconds(60));
        when(refreshTokenRepository.findByTokenHash(AuthService.sha256Hex(rawToken)))
                .thenReturn(Optional.of(revoked));

        assertThatThrownBy(() -> authService.refresh(new RefreshTokenRequest(rawToken)))
                .isInstanceOf(LocatorException.class)
                .hasMessage("Refresh token has been revoked");

        verify(refreshTokenRepository).revokeAllActiveByUserId(userId, fixedNow);
    }

    @Test
    void rejectsExpiredRefreshToken() {
        String rawToken = "expired-refresh-token";
        RefreshTokenEntity expired = new RefreshTokenEntity(
                UUID.randomUUID(),
                UUID.randomUUID(),
                AuthService.sha256Hex(rawToken),
                fixedNow.minusSeconds(1)
        );
        when(refreshTokenRepository.findByTokenHash(AuthService.sha256Hex(rawToken)))
                .thenReturn(Optional.of(expired));

        assertThatThrownBy(() -> authService.refresh(new RefreshTokenRequest(rawToken)))
                .isInstanceOf(LocatorException.class)
                .hasMessage("Refresh token has expired");
    }
}
