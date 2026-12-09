package fixtures.manaroute;

import java.security.SecureRandom;
import java.util.Base64;
import java.util.List;

import org.springframework.test.context.DynamicPropertyRegistry;

public final class JwtTestKeys {

    public static final String ISSUER = "urn:manaroute:test";
    public static final String AUDIENCE = "manaroute-test";
    public static final String ACTIVE_KEY_ID = "test-2026";
    public static final String ACTIVE_KEY = generate();
    public static final List<String> ARGUMENTS = List.of(
            "--manaroute.jwt.issuer=" + ISSUER,
            "--manaroute.jwt.audience=" + AUDIENCE,
            "--manaroute.jwt.active-key-id=" + ACTIVE_KEY_ID,
            "--manaroute.jwt.verification-keys=" + ACTIVE_KEY_ID + "=" + ACTIVE_KEY);

    private JwtTestKeys() {
    }

    public static String generate() {
        byte[] bytes = new byte[32];
        new SecureRandom().nextBytes(bytes);
        return Base64.getEncoder().encodeToString(bytes);
    }

    public static void configure(DynamicPropertyRegistry registry) {
        registry.add("manaroute.jwt.issuer", () -> ISSUER);
        registry.add("manaroute.jwt.audience", () -> AUDIENCE);
        registry.add("manaroute.jwt.active-key-id", () -> ACTIVE_KEY_ID);
        registry.add("manaroute.jwt.verification-keys", () -> ACTIVE_KEY_ID + "=" + ACTIVE_KEY);
    }
}
