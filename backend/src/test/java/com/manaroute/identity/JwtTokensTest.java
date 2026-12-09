package com.manaroute.identity;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.JWSObject;
import com.nimbusds.jose.Payload;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.util.JSONObjectUtils;
import fixtures.manaroute.JwtTestKeys;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtValidationException;

import static fixtures.manaroute.JwtTestKeys.AUDIENCE;
import static fixtures.manaroute.JwtTestKeys.ISSUER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtTokensTest {

    static final Instant NOW = Instant.parse("2026-12-08T07:00:00Z");
    private static final String OLD_KEY = JwtTestKeys.generate();
    private static final String NEW_KEY = JwtTestKeys.generate();
    private static final String WRONG_KEY = JwtTestKeys.generate();
    private static final String KEYS = "old=" + OLD_KEY + ",new=" + NEW_KEY;

    @Test
    void acceptsOnlyATrustedKeyIdAndAlgorithmWithAValidSignature() throws Exception {
        var decoder = tokens("new", KEYS).decoder();
        assertThat(decoder.decode(sign("new", NEW_KEY, JWSAlgorithm.HS256, claims())).getSubject())
                .isEqualTo("9007199254740993");

        for (String token : List.of(sign("new", WRONG_KEY, JWSAlgorithm.HS256, claims()),
                sign("other", NEW_KEY, JWSAlgorithm.HS256, claims()), sign(null, NEW_KEY, JWSAlgorithm.HS256, claims()),
                sign("new", NEW_KEY, JWSAlgorithm.HS256, claims()) + ".invalid",
                sign("new", largeKey(), JWSAlgorithm.HS384, claims()), "malformed")) {
            assertThatThrownBy(() -> decoder.decode(token)).isInstanceOf(JwtException.class);
        }
    }

    @Test
    void requiresExactIssuerAndAudience() throws Exception {
        var decoder = tokens("new", KEYS).decoder();
        for (var rejected : Map.<String, Object>of("iss", ISSUER + "/wrong", "aud", List.of(AUDIENCE, "another"))
                .entrySet()) {
            var claims = claims();
            claims.put(rejected.getKey(), rejected.getValue());
            String token = sign("new", NEW_KEY, JWSAlgorithm.HS256, claims);
            assertThatThrownBy(() -> decoder.decode(token)).isInstanceOf(JwtValidationException.class);
        }
        var claims = claims();
        claims.put("aud", List.of("another"));
        String token = sign("new", NEW_KEY, JWSAlgorithm.HS256, claims);
        assertThatThrownBy(() -> decoder.decode(token)).isInstanceOf(JwtValidationException.class);
    }

    @Test
    void rejectsMissingRequiredClaimsAndInvalidSubjectRepresentations() throws Exception {
        var decoder = tokens("new", KEYS).decoder();
        for (String key : claims().keySet()) {
            var claims = claims();
            claims.remove(key);
            String token = sign("new", NEW_KEY, JWSAlgorithm.HS256, claims);
            assertThatThrownBy(() -> decoder.decode(token)).isInstanceOf(JwtException.class);
        }
        for (Object invalid : List.of("0", "-4", "0008", "9223372036854775808", "12 ", "４", 123L, true)) {
            var claims = claims();
            claims.put("sub", invalid);
            String token = sign("new", NEW_KEY, JWSAlgorithm.HS256, claims);
            assertThatThrownBy(() -> decoder.decode(token)).isInstanceOf(JwtException.class);
        }
    }

    @Test
    void expirationHasZeroSkewAndIssuedAtCannotBeInTheFuture() throws Exception {
        var decoder = tokens("new", KEYS).decoder();
        var claims = claims();
        claims.put("iat", NOW.getEpochSecond() - 120);
        claims.put("exp", NOW.getEpochSecond());
        String expired = sign("new", NEW_KEY, JWSAlgorithm.HS256, claims);
        assertThatThrownBy(() -> decoder.decode(expired)).isInstanceOfSatisfying(JwtValidationException.class,
                failure -> assertThat(failure.getErrors()).anyMatch(error -> JwtTokens.EXPIRED.equals(error.getErrorCode())));
        claims.put("exp", NOW.getEpochSecond() + 1);
        assertThat(decoder.decode(sign("new", NEW_KEY, JWSAlgorithm.HS256, claims)).getExpiresAt())
                .isEqualTo(NOW.plusSeconds(1));

        claims.put("iat", NOW.getEpochSecond() + 1);
        claims.put("exp", NOW.getEpochSecond() + 5);
        String futureIssued = sign("new", NEW_KEY, JWSAlgorithm.HS256, claims);
        assertThatThrownBy(() -> decoder.decode(futureIssued)).isInstanceOf(JwtValidationException.class);
    }

    @Test
    void acceptsExactlyThirtyMinutesAndRejectsOneSecondMore() throws Exception {
        var decoder = tokens("new", KEYS).decoder();
        var claims = claims();
        String maximum = sign("new", NEW_KEY, JWSAlgorithm.HS256, claims);
        var jwt = decoder.decode(maximum);
        assertThat(Duration.between(jwt.getIssuedAt(), jwt.getExpiresAt())).isEqualTo(Duration.ofSeconds(1800));

        claims.put("exp", NOW.plusSeconds(1801).getEpochSecond());
        String tooLong = sign("new", NEW_KEY, JWSAlgorithm.HS256, claims);
        assertThatThrownBy(() -> decoder.decode(tooLong)).isInstanceOf(JwtValidationException.class);
    }

    @Test
    void rejectsExpirationAtOrBeforeIssuedAt() throws Exception {
        var decoder = tokens("new", KEYS).decoder();
        var claims = claims();
        for (long expiration : List.of(NOW.getEpochSecond(), NOW.minusSeconds(1).getEpochSecond())) {
            claims.put("exp", expiration);
            String token = sign("new", NEW_KEY, JWSAlgorithm.HS256, claims);
            assertThatThrownBy(() -> decoder.decode(token)).isInstanceOf(JwtException.class);
        }
    }

    @Test
    void rejectsFutureAndMalformedNotBeforeClaims() throws Exception {
        var decoder = tokens("new", KEYS).decoder();
        var claims = claims();
        claims.put("nbf", NOW.getEpochSecond());
        var jwt = decoder.decode(sign("new", NEW_KEY, JWSAlgorithm.HS256, claims));
        assertThat(jwt.getNotBefore()).isEqualTo(NOW);

        claims.put("nbf", NOW.plusSeconds(1).getEpochSecond());
        String future = sign("new", NEW_KEY, JWSAlgorithm.HS256, claims);
        assertThatThrownBy(() -> decoder.decode(future)).isInstanceOf(JwtValidationException.class);

        for (Object invalid : List.of(Long.toString(NOW.getEpochSecond()), false, NOW.getEpochSecond() + 0.5)) {
            claims.put("nbf", invalid);
            String malformed = sign("new", NEW_KEY, JWSAlgorithm.HS256, claims);
            assertThatThrownBy(() -> decoder.decode(malformed)).isInstanceOf(JwtException.class);
        }
        claims.put("nbf", null);
        String missingValue = sign("new", NEW_KEY, JWSAlgorithm.HS256, claims);
        assertThatThrownBy(() -> decoder.decode(missingValue)).isInstanceOf(JwtException.class);
    }

    @Test
    void rejectsMalformedAndOverflowingTimestampsBeforeConversion() throws Exception {
        var decoder = tokens("new", KEYS).decoder();
        var claims = claims();
        // Converting these seconds to milliseconds with unchecked multiplication wraps to the valid test dates.
        long wrapOffset = 1L << 61;
        claims.put("iat", NOW.getEpochSecond() + wrapOffset);
        claims.put("exp", NOW.plusSeconds(1800).getEpochSecond() + wrapOffset);
        String wrapped = sign("new", NEW_KEY, JWSAlgorithm.HS256, claims);
        assertThatThrownBy(() -> decoder.decode(wrapped)).isInstanceOf(JwtException.class);

        claims.put("iat", NOW.getEpochSecond());
        for (Object invalid : List.of("later", NOW.plusSeconds(1800).getEpochSecond() + 0.5, Long.MAX_VALUE)) {
            claims.put("exp", invalid);
            String malformed = sign("new", NEW_KEY, JWSAlgorithm.HS256, claims);
            assertThatThrownBy(() -> decoder.decode(malformed)).isInstanceOf(JwtException.class);
        }
    }

    @Test
    void acceptsOldKeyDuringOverlapAndRejectsItAfterRemoval() throws Exception {
        String oldToken = sign("old", OLD_KEY, JWSAlgorithm.HS256, claims());
        String newToken = sign("new", NEW_KEY, JWSAlgorithm.HS256, claims());
        var overlap = tokens("new", KEYS).decoder();
        assertThat(overlap.decode(oldToken).getSubject()).isEqualTo(overlap.decode(newToken).getSubject());
        var rotated = tokens("new", "new=" + NEW_KEY).decoder();
        assertThat(rotated.decode(newToken).getSubject()).isEqualTo("9007199254740993");
        assertThatThrownBy(() -> rotated.decode(oldToken)).isInstanceOf(JwtException.class);
    }

    @Test
    void rejectsMissingPlaceholderUndersizedDuplicateAndUnselectedKeys() {
        String shortKey = Base64.getEncoder().encodeToString(new byte[31]);
        String placeholder = Base64.getEncoder().encodeToString(
                "replace_with_a_secure_random_key_before_starting".getBytes(StandardCharsets.US_ASCII));
        for (String settings : List.of("", "new=replace-me", "new=" + shortKey, "new=" + placeholder,
                "new=" + NEW_KEY + ",new=" + NEW_KEY, "old=" + OLD_KEY)) {
            assertThatThrownBy(() -> tokens("new", settings)).isInstanceOf(IllegalStateException.class);
        }
        assertThatThrownBy(() -> new JwtTokens(ISSUER, AUDIENCE, "HS384", "new", KEYS,
                Duration.ofMinutes(30), Clock.fixed(NOW, ZoneOffset.UTC))).isInstanceOf(IllegalStateException.class);
    }

    static Map<String, Object> claims() {
        return new LinkedHashMap<>(Map.of("sub", "9007199254740993", "iss", ISSUER,
                "aud", List.of(AUDIENCE), "iat", NOW.getEpochSecond(), "exp", NOW.plusSeconds(1800).getEpochSecond()));
    }

    static String sign(String kid, String base64, JWSAlgorithm algorithm, Map<String, Object> claims)
            throws Exception {
        var header = new JWSHeader.Builder(algorithm).keyID(kid).build();
        var jws = new JWSObject(header, new Payload(JSONObjectUtils.toJSONString(claims)));
        jws.sign(new MACSigner(Base64.getDecoder().decode(base64)));
        return jws.serialize();
    }

    private static String largeKey() {
        byte[] first = Base64.getDecoder().decode(NEW_KEY);
        byte[] second = Base64.getDecoder().decode(OLD_KEY);
        byte[] combined = new byte[first.length + second.length];
        System.arraycopy(first, 0, combined, 0, first.length);
        System.arraycopy(second, 0, combined, first.length, second.length);
        return Base64.getEncoder().encodeToString(combined);
    }

    private JwtTokens tokens(String active, String keys) {
        return new JwtTokens(ISSUER, AUDIENCE, "HS256", active, keys, Duration.ofMinutes(30),
                Clock.fixed(NOW, ZoneOffset.UTC));
    }
}
