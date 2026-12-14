package com.locator.identity.security;

import com.locator.identity.domain.entity.UserEntity;
import com.locator.identity.domain.model.UserRole;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;

/**
 * Generates and verifies RS256 JWT access tokens.
 */
@Service
public class JwtTokenService {

    private static final String CLAIM_ROLE = "role";
    private static final String CLAIM_EMAIL = "email";
    private static final String CLAIM_LANGUAGE = "preferredLanguage";
    private static final String CLAIM_TOKEN_TYPE = "token_type";
    private static final String ACCESS_TOKEN_TYPE = "access";

    private final RsaKeyProvider keyProvider;
    private final JwtProperties properties;
    private final Clock clock;

    public JwtTokenService(RsaKeyProvider keyProvider, JwtProperties properties, Clock clock) {
        this.keyProvider = keyProvider;
        this.properties = properties;
        this.clock = clock;
    }

    public String generateAccessToken(UserEntity user) {
        Instant now = clock.instant();
        Instant expiresAt = now.plusSeconds(properties.accessTokenTtlSeconds());

        return Jwts.builder()
                .header()
                .keyId(keyProvider.getKeyId())
                .and()
                .id(UUID.randomUUID().toString())
                .subject(user.getId().toString())
                .issuer(properties.issuer())
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiresAt))
                .claim(CLAIM_ROLE, user.getRole().name())
                .claim(CLAIM_EMAIL, user.getEmail())
                .claim(CLAIM_LANGUAGE, user.getPreferredLanguage())
                .claim(CLAIM_TOKEN_TYPE, ACCESS_TOKEN_TYPE)
                .signWith(keyProvider.getPrivateKey(), Jwts.SIG.RS256)
                .compact();
    }

    public AuthenticatedUserPrincipal parseAndValidateAccessToken(String token) {
        Claims claims = Jwts.parser()
                .verifyWith(keyProvider.getPublicKey())
                .requireIssuer(properties.issuer())
                .clock(() -> Date.from(clock.instant()))
                .build()
                .parseSignedClaims(token)
                .getPayload();

        String tokenType = claims.get(CLAIM_TOKEN_TYPE, String.class);
        if (!ACCESS_TOKEN_TYPE.equals(tokenType)) {
            throw new JwtException("Invalid token_type claim");
        }

        UUID userId = UUID.fromString(claims.getSubject());
        String email = claims.get(CLAIM_EMAIL, String.class);
        UserRole role = UserRole.valueOf(claims.get(CLAIM_ROLE, String.class));
        return new AuthenticatedUserPrincipal(userId, email, role);
    }
}
