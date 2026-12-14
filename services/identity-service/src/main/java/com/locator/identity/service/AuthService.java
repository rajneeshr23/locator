package com.locator.identity.service;

import com.locator.common.error.LocatorException;
import com.locator.identity.domain.entity.RefreshTokenEntity;
import com.locator.identity.domain.entity.UserEntity;
import com.locator.identity.domain.model.UserRole;
import com.locator.identity.dto.request.LoginRequest;
import com.locator.identity.dto.request.RefreshTokenRequest;
import com.locator.identity.dto.request.RegisterRequest;
import com.locator.identity.dto.response.AuthResponse;
import com.locator.identity.mapper.UserMapper;
import com.locator.identity.repository.RefreshTokenRepository;
import com.locator.identity.repository.UserRepository;
import com.locator.identity.security.JwtProperties;
import com.locator.identity.security.JwtTokenService;
import com.locator.identity.security.SecurityProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;
import java.util.UUID;

@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final String DEFAULT_LANGUAGE = "en";

    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenService jwtTokenService;
    private final JwtProperties jwtProperties;
    private final SecurityProperties securityProperties;
    private final UserMapper userMapper;
    private final Clock clock;

    public AuthService(
            UserRepository userRepository,
            RefreshTokenRepository refreshTokenRepository,
            PasswordEncoder passwordEncoder,
            JwtTokenService jwtTokenService,
            JwtProperties jwtProperties,
            SecurityProperties securityProperties,
            UserMapper userMapper,
            Clock clock
    ) {
        this.userRepository = userRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtTokenService = jwtTokenService;
        this.jwtProperties = jwtProperties;
        this.securityProperties = securityProperties;
        this.userMapper = userMapper;
        this.clock = clock;
    }

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        if (request.role() == UserRole.ADMIN && !securityProperties.allowAdminSelfRegistration()) {
            throw LocatorException.forbidden(
                    "ADMIN_REGISTRATION_FORBIDDEN",
                    "Self-registration as ADMIN is disabled");
        }

        String normalizedEmail = request.email().trim().toLowerCase(Locale.ROOT);
        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw LocatorException.conflict("DUPLICATE_EMAIL", "An account with this email already exists");
        }

        String normalizedPhone = normalizePhone(request.phone());
        if (normalizedPhone != null && userRepository.existsByPhone(normalizedPhone)) {
            throw LocatorException.conflict("DUPLICATE_PHONE", "An account with this phone number already exists");
        }

        String language = request.preferredLanguage() == null || request.preferredLanguage().isBlank()
                ? DEFAULT_LANGUAGE
                : request.preferredLanguage().trim();

        UserEntity user = new UserEntity(
                UUID.randomUUID(),
                request.name().trim(),
                normalizedEmail,
                normalizedPhone,
                passwordEncoder.encode(request.password()),
                request.role(),
                language
        );

        UserEntity savedUser = userRepository.save(user);
        log.info("Registered user id={} role={}", savedUser.getId(), savedUser.getRole());
        return issueTokenPair(savedUser);
    }

    @Transactional
    public AuthResponse login(LoginRequest request) {
        String normalizedEmail = request.email().trim().toLowerCase(Locale.ROOT);
        UserEntity user = userRepository.findByEmailIgnoreCase(normalizedEmail)
                .orElseThrow(() -> LocatorException.unauthorized("INVALID_CREDENTIALS", "Invalid email or password"));

        if (!user.isEnabled() || !passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw LocatorException.unauthorized("INVALID_CREDENTIALS", "Invalid email or password");
        }

        log.info("User logged in id={} role={}", user.getId(), user.getRole());
        return issueTokenPair(user);
    }

    @Transactional(noRollbackFor = LocatorException.class)
    public AuthResponse refresh(RefreshTokenRequest request) {
        String tokenHash = sha256Hex(request.refreshToken().trim());
        RefreshTokenEntity existing = refreshTokenRepository.findByTokenHash(tokenHash)
                .orElseThrow(() -> LocatorException.unauthorized("INVALID_REFRESH_TOKEN", "Refresh token is invalid"));

        Instant now = clock.instant();
        if (existing.isRevoked()) {
            // Reuse of an already-rotated token revokes all active tokens for that user.
            refreshTokenRepository.revokeAllActiveByUserId(existing.getUserId(), now);
            throw LocatorException.unauthorized("REFRESH_TOKEN_REVOKED", "Refresh token has been revoked");
        }
        if (existing.isExpired(now)) {
            throw LocatorException.unauthorized("REFRESH_TOKEN_EXPIRED", "Refresh token has expired");
        }

        UserEntity user = userRepository.findById(existing.getUserId())
                .filter(UserEntity::isEnabled)
                .orElseThrow(() -> LocatorException.unauthorized("USER_INACTIVE", "User account is unavailable"));

        existing.revoke(now);
        refreshTokenRepository.save(existing);

        return issueTokenPair(user);
    }

    @Transactional
    public void logout(UUID authenticatedUserId, RefreshTokenRequest request) {
        String tokenHash = sha256Hex(request.refreshToken().trim());
        RefreshTokenEntity existing = refreshTokenRepository.findByTokenHash(tokenHash)
                .orElseThrow(() -> LocatorException.unauthorized("INVALID_REFRESH_TOKEN", "Refresh token is invalid"));

        if (!existing.getUserId().equals(authenticatedUserId)) {
            throw LocatorException.forbidden("TOKEN_OWNERSHIP_MISMATCH", "Cannot revoke another user's refresh token");
        }

        if (!existing.isRevoked()) {
            existing.revoke(clock.instant());
            refreshTokenRepository.save(existing);
        }
        log.info("Revoked refresh token for user id={}", authenticatedUserId);
    }

    private AuthResponse issueTokenPair(UserEntity user) {
        String accessToken = jwtTokenService.generateAccessToken(user);
        String rawRefreshToken = generateOpaqueRefreshToken();
        Instant expiresAt = clock.instant().plusSeconds(jwtProperties.refreshTokenTtlSeconds());

        RefreshTokenEntity refreshEntity = new RefreshTokenEntity(
                UUID.randomUUID(),
                user.getId(),
                sha256Hex(rawRefreshToken),
                expiresAt
        );
        refreshTokenRepository.save(refreshEntity);

        return new AuthResponse(
                accessToken,
                rawRefreshToken,
                "Bearer",
                jwtProperties.accessTokenTtlSeconds(),
                userMapper.toProfileResponse(user)
        );
    }

    private static String generateOpaqueRefreshToken() {
        byte[] bytes = new byte[48];
        SECURE_RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    static String sha256Hex(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 algorithm unavailable", ex);
        }
    }

    private static String normalizePhone(String phone) {
        if (phone == null || phone.isBlank()) {
            return null;
        }
        return phone.trim();
    }
}
