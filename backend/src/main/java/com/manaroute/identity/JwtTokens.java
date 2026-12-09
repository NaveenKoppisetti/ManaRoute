package com.manaroute.identity;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.Base64;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import com.manaroute.user.UserAccount;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.OctetSequenceKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import com.nimbusds.jose.proc.SecurityContext;
import com.nimbusds.jwt.JWT;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.nimbusds.jwt.proc.BadJWTException;
import com.nimbusds.jwt.proc.DefaultJWTProcessor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.stereotype.Component;

@Component
class JwtTokens {

    static final String EXPIRED = "token_expired";
    private static final Duration MAX_LIFETIME = Duration.ofMinutes(30);
    private static final Pattern KEY_ID = Pattern.compile("[A-Za-z0-9._-]{1,64}");
    private static final Pattern SUBJECT = Pattern.compile("[1-9][0-9]{0,18}");
    private static final String MAX_SUBJECT = Long.toString(Long.MAX_VALUE);
    private static final OAuth2Error INVALID = new OAuth2Error("invalid_token");
    private static final OAuth2Error EXPIRATION = new OAuth2Error(EXPIRED);

    private final String issuer;
    private final String audience;
    private final long lifetimeSeconds;
    private final Clock clock;
    private final JwsHeader header;
    private final JwtEncoder encoder;
    private final JwtDecoder decoder;

    JwtTokens(@Value("${manaroute.jwt.issuer}") String issuer,
              @Value("${manaroute.jwt.audience}") String audience,
              @Value("${manaroute.jwt.algorithm}") String algorithm,
              @Value("${manaroute.jwt.active-key-id}") String activeKeyId,
              @Value("${manaroute.jwt.verification-keys}") String verificationKeys,
              @Value("${manaroute.jwt.lifetime}") Duration lifetime,
              Clock clock) {
        if (issuer.isBlank() || audience.isBlank() || !JWSAlgorithm.HS256.getName().equals(algorithm)
                || lifetime.isNegative() || lifetime.isZero() || lifetime.getNano() != 0
                || lifetime.compareTo(MAX_LIFETIME) > 0) {
            throw new IllegalStateException("Invalid JWT issuer, audience, algorithm or lifetime configuration.");
        }

        var keys = verificationKeys(verificationKeys);
        var activeKey = keys.get(activeKeyId);
        if (activeKey == null) {
            throw new IllegalStateException("JWT active key ID must identify a configured verification key.");
        }

        this.issuer = issuer;
        this.audience = audience;
        this.lifetimeSeconds = lifetime.toSeconds();
        this.clock = clock;
        this.header = JwsHeader.with(MacAlgorithm.HS256).keyId(activeKeyId).build();
        var signingKey = new OctetSequenceKey.Builder(activeKey).keyID(activeKeyId)
                .algorithm(JWSAlgorithm.HS256).build();
        this.encoder = new NimbusJwtEncoder(new ImmutableJWKSet<>(new JWKSet(signingKey)));
        this.decoder = decoder(keys);
    }

    JwtDecoder decoder() {
        return decoder;
    }

    IdentityDtos.AuthResponse issue(UserAccount account) {
        Instant issuedAt = clock.instant().truncatedTo(ChronoUnit.SECONDS);
        String subject = account.getId().toString();
        var claims = JwtClaimsSet.builder()
                .subject(subject)
                .issuer(issuer)
                .audience(List.of(audience))
                .issuedAt(issuedAt)
                .expiresAt(issuedAt.plusSeconds(lifetimeSeconds))
                .build();
        var jwt = encoder.encode(JwtEncoderParameters.from(header, claims));
        return new IdentityDtos.AuthResponse(jwt.getTokenValue(), "Bearer", lifetimeSeconds, subject,
                account.getFullName(), account.getRole());
    }

    private JwtDecoder decoder(Map<String, SecretKey> keys) {
        var processor = new DefaultJWTProcessor<SecurityContext>() {
            @Override
            protected JWTClaimsSet extractJWTClaimsSet(JWT jwt) throws BadJWTException {
                // Nimbus can coerce a numeric subject to text when parsing standard claims.
                if (!(jwt instanceof SignedJWT signed)) {
                    throw new BadJWTException("A signed access token is required.");
                }
                var raw = signed.getPayload().toJSONObject();
                if (raw == null || !(raw.get("sub") instanceof String) || !(raw.get("iss") instanceof String)
                        || !isEpochSecond(raw.get("iat")) || !isEpochSecond(raw.get("exp"))
                        || (raw.containsKey("nbf") && !isEpochSecond(raw.get("nbf")))) {
                    throw new BadJWTException("Invalid access token claims.");
                }
                Object audienceClaim = raw.get("aud");
                if (!(audienceClaim instanceof String) && (!(audienceClaim instanceof List<?> members)
                        || members.stream().anyMatch(member -> !(member instanceof String)))) {
                    throw new BadJWTException("Invalid access token audience.");
                }
                return super.extractJWTClaimsSet(jwt);
            }
        };
        processor.setJWSKeySelector((jwsHeader, context) -> {
            String kid = jwsHeader.getKeyID();
            if (!JWSAlgorithm.HS256.equals(jwsHeader.getAlgorithm()) || kid == null) {
                return List.of();
            }
            var key = keys.get(kid);
            return key == null ? List.of() : List.of(key);
        });
        processor.setJWTClaimsSetVerifier((claims, context) -> {
            // Spring validates the verified claims with the application clock below.
        });
        var decoder = new NimbusJwtDecoder(processor);
        decoder.setClaimSetConverter(claims -> {
            var converted = new HashMap<>(claims);
            for (String timestamp : List.of("iat", "exp", "nbf")) {
                if (converted.get(timestamp) instanceof Date date) {
                    converted.put(timestamp, date.toInstant());
                }
            }
            return converted;
        });
        decoder.setJwtValidator(this::validate);
        return decoder;
    }

    private OAuth2TokenValidatorResult validate(Jwt jwt) {
        Instant now = clock.instant();
        Object subject = jwt.getClaims().get("sub");
        Object notBefore = jwt.getClaims().get("nbf");
        Instant issuedAt = jwt.getIssuedAt();
        Instant expiresAt = jwt.getExpiresAt();
        if (!(subject instanceof String id) || !validSubject(id)
                || !issuer.equals(jwt.getClaims().get("iss"))
                || !List.of(audience).equals(jwt.getClaims().get("aud"))
                || issuedAt == null || issuedAt.isAfter(now)
                || expiresAt == null || !expiresAt.isAfter(issuedAt)
                || Duration.between(issuedAt, expiresAt).compareTo(MAX_LIFETIME) > 0
                || (notBefore != null && (!(notBefore instanceof Instant start) || start.isAfter(now)))) {
            return OAuth2TokenValidatorResult.failure(INVALID);
        }
        if (!expiresAt.isAfter(now)) {
            return OAuth2TokenValidatorResult.failure(EXPIRATION);
        }
        return OAuth2TokenValidatorResult.success();
    }

    private static boolean isEpochSecond(Object value) {
        // ManaRoute issues integer seconds. Reject truncation or overflow in Nimbus's Date conversion.
        return value instanceof Long seconds && seconds >= Long.MIN_VALUE / 1000
                && seconds <= Long.MAX_VALUE / 1000;
    }

    private static boolean validSubject(String value) {
        return SUBJECT.matcher(value).matches()
                && (value.length() < MAX_SUBJECT.length() || value.compareTo(MAX_SUBJECT) <= 0);
    }

    private static Map<String, SecretKey> verificationKeys(String configuration) {
        Map<String, SecretKey> keys = new HashMap<>();
        for (String entry : configuration.split(",", -1)) {
            int separator = entry.indexOf('=');
            if (separator < 1 || keys.size() >= 8) {
                throw invalidKeyConfiguration();
            }
            String id = entry.substring(0, separator);
            if (!KEY_ID.matcher(id).matches() || keys.containsKey(id)) {
                throw invalidKeyConfiguration();
            }
            keys.put(id, parseKey(entry.substring(separator + 1)));
        }
        return Map.copyOf(keys);
    }

    private static SecretKey parseKey(String encoded) {
        byte[] bytes;
        try {
            bytes = Base64.getDecoder().decode(encoded);
        } catch (IllegalArgumentException exception) {
            throw invalidKeyConfiguration();
        }

        try {
            Set<Byte> distinctBytes = new HashSet<>();
            for (byte value : bytes) {
                distinctBytes.add(value);
            }
            if (bytes.length < 32 || distinctBytes.size() < 16
                    || startsWith(bytes, "replace") || startsWith(bytes, "change") || startsWith(bytes, "placeholder")) {
                throw invalidKeyConfiguration();
            }
            return new SecretKeySpec(bytes, "HmacSHA256");
        } finally {
            Arrays.fill(bytes, (byte) 0);
        }
    }

    private static boolean startsWith(byte[] bytes, String prefix) {
        for (int index = 0; index < prefix.length(); index++) {
            if (Character.toLowerCase(bytes[index]) != prefix.charAt(index)) {
                return false;
            }
        }
        return true;
    }

    private static IllegalStateException invalidKeyConfiguration() {
        return new IllegalStateException("Configure up to eight unique JWT key IDs with random Base64 keys.");
    }
}
