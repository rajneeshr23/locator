package com.locator.identity.security;

import com.locator.identity.domain.entity.UserEntity;
import com.locator.identity.domain.model.UserRole;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import org.junit.jupiter.api.Test;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtTokenServiceUnitTest {

    @Test
    void generatesAndValidatesRs256AccessTokenWithClaims() throws Exception {
        KeyPair keyPair = generateRsaKeyPair();
        JwtProperties props = buildProps(keyPair, 900);
        Clock fixedClock = Clock.fixed(Instant.parse("2026-12-14T12:00:00Z"), ZoneOffset.UTC);

        RsaKeyProvider keyProvider = new RsaKeyProvider(props);
        JwtTokenService tokenService = new JwtTokenService(keyProvider, props, fixedClock);

        UserEntity user = new UserEntity(
                UUID.randomUUID(),
                "Asha",
                "asha@example.com",
                null,
                "hashed",
                UserRole.DELIVERY_PARTNER,
                "hi"
        );

        String token = tokenService.generateAccessToken(user);
        AuthenticatedUserPrincipal principal = tokenService.parseAndValidateAccessToken(token);

        assertThat(principal.userId()).isEqualTo(user.getId());
        assertThat(principal.email()).isEqualTo("asha@example.com");
        assertThat(principal.role()).isEqualTo(UserRole.DELIVERY_PARTNER);
        assertThat(keyProvider.toJwkSet()).containsKey("keys");
    }

    @Test
    void rejectsExpiredAccessToken() throws Exception {
        KeyPair keyPair = generateRsaKeyPair();
        JwtProperties props = buildProps(keyPair, 60);
        Instant issuedAt = Instant.parse("2026-12-14T12:00:00Z");

        RsaKeyProvider keyProvider = new RsaKeyProvider(props);
        JwtTokenService issuerService = new JwtTokenService(keyProvider, props, Clock.fixed(issuedAt, ZoneOffset.UTC));
        JwtTokenService verifierLater = new JwtTokenService(
                keyProvider,
                props,
                Clock.fixed(issuedAt.plus(Duration.ofSeconds(120)), ZoneOffset.UTC)
        );

        UserEntity user = new UserEntity(
                UUID.randomUUID(), "Ravi", "ravi@example.com", null, "hashed", UserRole.CUSTOMER, "en");
        String token = issuerService.generateAccessToken(user);

        assertThatThrownBy(() -> verifierLater.parseAndValidateAccessToken(token))
                .isInstanceOf(ExpiredJwtException.class);
    }

    @Test
    void rejectsTokenSignedByDifferentPrivateKey() throws Exception {
        KeyPair keyPairA = generateRsaKeyPair();
        KeyPair keyPairB = generateRsaKeyPair();
        Clock clock = Clock.fixed(Instant.parse("2026-12-14T12:00:00Z"), ZoneOffset.UTC);

        JwtTokenService serviceA = new JwtTokenService(
                new RsaKeyProvider(buildProps(keyPairA, 900)), buildProps(keyPairA, 900), clock);
        JwtTokenService serviceB = new JwtTokenService(
                new RsaKeyProvider(buildProps(keyPairB, 900)), buildProps(keyPairB, 900), clock);

        UserEntity user = new UserEntity(
                UUID.randomUUID(), "Meera", "meera@example.com", null, "hashed", UserRole.CUSTOMER, "ta");
        String tokenFromA = serviceA.generateAccessToken(user);

        assertThatThrownBy(() -> serviceB.parseAndValidateAccessToken(tokenFromA))
                .isInstanceOf(JwtException.class);
    }

    @Test
    void failsFastWhenKeysAreMissing() {
        JwtProperties missing = new JwtProperties("locator-identity", "k1", 900, 604800, "", "");
        assertThatThrownBy(() -> new RsaKeyProvider(missing))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("JWT_PRIVATE_KEY_PEM");
    }

    private static KeyPair generateRsaKeyPair() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        return generator.generateKeyPair();
    }

    private static JwtProperties buildProps(KeyPair keyPair, long ttlSeconds) {
        String priv = "-----BEGIN PRIVATE KEY-----\n"
                + Base64.getMimeEncoder(64, "\n".getBytes()).encodeToString(keyPair.getPrivate().getEncoded())
                + "\n-----END PRIVATE KEY-----";
        String pub = "-----BEGIN PUBLIC KEY-----\n"
                + Base64.getMimeEncoder(64, "\n".getBytes()).encodeToString(keyPair.getPublic().getEncoded())
                + "\n-----END PUBLIC KEY-----";
        return new JwtProperties("locator-identity", "locator-rsa-1", ttlSeconds, 604800, priv, pub);
    }
}
