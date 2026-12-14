package com.locator.identity.security;

import org.springframework.stereotype.Component;

import java.math.BigInteger;
import java.security.KeyFactory;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;
import java.util.List;
import java.util.Map;

/**
 * Loads RSA signing/verification keys exclusively from environment-injected PEM configuration.
 */
@Component
public class RsaKeyProvider {

    private final RSAPrivateKey privateKey;
    private final RSAPublicKey publicKey;
    private final String keyId;

    public RsaKeyProvider(JwtProperties properties) {
        if (properties.privateKeyPem() == null || properties.privateKeyPem().isBlank()
                || properties.publicKeyPem() == null || properties.publicKeyPem().isBlank()) {
            throw new IllegalStateException(
                    "JWT_PRIVATE_KEY_PEM and JWT_PUBLIC_KEY_PEM must be configured via environment variables");
        }
        this.privateKey = parsePrivateKey(properties.privateKeyPem());
        this.publicKey = parsePublicKey(properties.publicKeyPem());
        this.keyId = properties.keyId() == null || properties.keyId().isBlank()
                ? "locator-rsa-1"
                : properties.keyId();
    }

    public RSAPrivateKey getPrivateKey() {
        return privateKey;
    }

    public RSAPublicKey getPublicKey() {
        return publicKey;
    }

    public String getKeyId() {
        return keyId;
    }

    public Map<String, Object> toJwkSet() {
        Map<String, Object> jwk = Map.of(
                "kty", "RSA",
                "use", "sig",
                "alg", "RS256",
                "kid", keyId,
                "n", base64UrlUnsigned(publicKey.getModulus()),
                "e", base64UrlUnsigned(publicKey.getPublicExponent())
        );
        return Map.of("keys", List.of(jwk));
    }

    private static RSAPrivateKey parsePrivateKey(String rawPem) {
        try {
            byte[] der = decodePem(rawPem, "PRIVATE KEY");
            return (RSAPrivateKey) KeyFactory.getInstance("RSA")
                    .generatePrivate(new PKCS8EncodedKeySpec(der));
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to parse RSA PKCS#8 private key from JWT_PRIVATE_KEY_PEM", ex);
        }
    }

    private static RSAPublicKey parsePublicKey(String rawPem) {
        try {
            byte[] der = decodePem(rawPem, "PUBLIC KEY");
            return (RSAPublicKey) KeyFactory.getInstance("RSA")
                    .generatePublic(new X509EncodedKeySpec(der));
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to parse RSA X.509 public key from JWT_PUBLIC_KEY_PEM", ex);
        }
    }

    private static byte[] decodePem(String rawPem, String type) {
        String normalized = rawPem.replace("\\n", "\n")
                .replace("-----BEGIN " + type + "-----", "")
                .replace("-----END " + type + "-----", "")
                .replaceAll("\\s+", "");
        return Base64.getDecoder().decode(normalized);
    }

    private static String base64UrlUnsigned(BigInteger value) {
        byte[] bytes = value.toByteArray();
        if (bytes.length > 1 && bytes[0] == 0) {
            byte[] stripped = new byte[bytes.length - 1];
            System.arraycopy(bytes, 1, stripped, 0, stripped.length);
            bytes = stripped;
        }
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
