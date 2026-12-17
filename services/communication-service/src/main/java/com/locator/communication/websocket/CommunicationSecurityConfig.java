package com.locator.communication.websocket;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.locator.common.error.ErrorResponse;
import com.locator.common.security.LocatorJwtProperties;
import com.locator.common.security.LocatorUserPrincipal;
import com.locator.common.web.CorrelationIdHolder;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.convert.converter.Converter;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;

import java.security.KeyFactory;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

@Configuration
@EnableMethodSecurity
@EnableConfigurationProperties(LocatorJwtProperties.class)
public class CommunicationSecurityConfig {

    @Bean
    @ConditionalOnMissingBean
    public JwtDecoder communicationJwtDecoder(LocatorJwtProperties properties) {
        NimbusJwtDecoder decoder;
        if (properties.publicKeyPem() != null && !properties.publicKeyPem().isBlank()) {
            decoder = NimbusJwtDecoder.withPublicKey(parsePublicKey(properties.publicKeyPem())).build();
        } else if (properties.jwksUri() != null && !properties.jwksUri().isBlank()) {
            decoder = NimbusJwtDecoder.withJwkSetUri(properties.jwksUri()).build();
        } else {
            throw new IllegalStateException(
                    "Either locator.security.jwt.public-key-pem or locator.security.jwt.jwks-uri must be configured");
        }
        String issuer = properties.issuer() == null || properties.issuer().isBlank()
                ? "locator-identity"
                : properties.issuer();
        OAuth2TokenValidator<Jwt> defaultValidator = JwtValidators.createDefaultWithIssuer(issuer);
        OAuth2TokenValidator<Jwt> accessTokenTypeValidator = jwt -> {
            String tokenType = jwt.getClaimAsString("token_type");
            return "access".equals(tokenType)
                    ? OAuth2TokenValidatorResult.success()
                    : OAuth2TokenValidatorResult.failure(
                            new OAuth2Error("invalid_token", "token_type must be access", null));
        };
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(defaultValidator, accessTokenTypeValidator));
        return decoder;
    }

    private static RSAPublicKey parsePublicKey(String rawPem) {
        try {
            String normalized = rawPem.replace("\\n", "\n")
                    .replace("-----BEGIN PUBLIC KEY-----", "")
                    .replace("-----END PUBLIC KEY-----", "")
                    .replaceAll("\\s+", "");
            byte[] der = Base64.getDecoder().decode(normalized);
            return (RSAPublicKey) KeyFactory.getInstance("RSA").generatePublic(new X509EncodedKeySpec(der));
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to parse RSA X.509 public key", ex);
        }
    }

    @Bean
    public SecurityFilterChain communicationSecurityFilterChain(
            HttpSecurity http,
            JwtDecoder jwtDecoder,
            ObjectMapper objectMapper
    ) throws Exception {
        Converter<Jwt, AbstractAuthenticationToken> jwtAuthConverter = jwt -> {
            UUID userId = UUID.fromString(jwt.getSubject());
            String email = jwt.getClaimAsString("email");
            String role = jwt.getClaimAsString("role");
            var principal = new LocatorUserPrincipal(userId, email, role);
            var authorities = role == null || role.isBlank()
                    ? List.<SimpleGrantedAuthority>of()
                    : List.of(new SimpleGrantedAuthority("ROLE_" + role));
            return new UsernamePasswordAuthenticationToken(principal, jwt, authorities);
        };

        AuthenticationEntryPoint entryPoint = (req, res, authEx) -> {
            res.setStatus(HttpStatus.UNAUTHORIZED.value());
            res.setContentType(MediaType.APPLICATION_JSON_VALUE);
            objectMapper.writeValue(res.getOutputStream(), ErrorResponse.of(
                    HttpStatus.UNAUTHORIZED.value(),
                    "UNAUTHORIZED",
                    "Authentication is required",
                    CorrelationIdHolder.getOrGenerate(),
                    req.getRequestURI(),
                    List.of()
            ));
        };

        AccessDeniedHandler accessDeniedHandler = (req, res, deniedEx) -> {
            res.setStatus(HttpStatus.FORBIDDEN.value());
            res.setContentType(MediaType.APPLICATION_JSON_VALUE);
            objectMapper.writeValue(res.getOutputStream(), ErrorResponse.of(
                    HttpStatus.FORBIDDEN.value(),
                    "FORBIDDEN",
                    "Insufficient permissions",
                    CorrelationIdHolder.getOrGenerate(),
                    req.getRequestURI(),
                    List.of()
            ));
        };

        return http
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint(entryPoint)
                        .accessDeniedHandler(accessDeniedHandler))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.GET,
                                "/actuator/health",
                                "/actuator/health/**",
                                "/actuator/prometheus",
                                "/v3/api-docs/**",
                                "/swagger-ui/**",
                                "/swagger-ui.html").permitAll()
                        // Handshake authorization is enforced inside JwtHandshakeInterceptor using RS256 JwtDecoder
                        .requestMatchers("/ws/communications/**").permitAll()
                        .anyRequest().authenticated())
                .oauth2ResourceServer(oauth2 -> oauth2
                        .authenticationEntryPoint(entryPoint)
                        .accessDeniedHandler(accessDeniedHandler)
                        .jwt(jwt -> jwt
                                .decoder(jwtDecoder)
                                .jwtAuthenticationConverter(jwtAuthConverter)))
                .build();
    }
}
