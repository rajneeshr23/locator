package com.locator.common.security;

import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LocatorResourceServerAutoConfigurationTest {

    @Test
    void buildsDecoderFromStaticPublicKeyPem() throws Exception {
        KeyPairGenerator gen = KeyPairGenerator.getInstance("RSA");
        gen.initialize(2048);
        KeyPair kp = gen.generateKeyPair();

        String pem = "-----BEGIN PUBLIC KEY-----\n"
                + Base64.getMimeEncoder(64, "\n".getBytes()).encodeToString(kp.getPublic().getEncoded())
                + "\n-----END PUBLIC KEY-----";

        var config = new LocatorResourceServerAutoConfiguration();
        JwtDecoder decoder = config.locatorJwtDecoder(new LocatorJwtProperties("locator-identity", pem, ""));
        assertThat(decoder).isNotNull();

        var principal = new LocatorUserPrincipal(UUID.randomUUID(), "a@b.com", "CUSTOMER");
        assertThat(principal.isCustomer()).isTrue();
        assertThat(principal.isAdmin()).isFalse();
    }

    @Test
    void failsFastWhenNeitherPublicKeyNorJwksUriIsConfigured() {
        var config = new LocatorResourceServerAutoConfiguration();
        assertThatThrownBy(() -> config.locatorJwtDecoder(new LocatorJwtProperties("locator-identity", "", "")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("JWT_PUBLIC_KEY_PEM");
    }
}
