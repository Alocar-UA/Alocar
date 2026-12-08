package pt.ua.tqs.alocar.application;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** BR12: activation links are 32 random bytes, Base64url without padding, stored only as SHA-256. */
class ActivationTokensTest {

    private final ActivationTokens tokens = new ActivationTokens();

    @Test
    void tokenIs43Base64UrlCharacters() {
        assertThat(tokens.newToken()).matches("[A-Za-z0-9_-]{43}");
    }

    @Test
    void twoTokensAreDifferent() {
        assertThat(tokens.newToken()).isNotEqualTo(tokens.newToken());
    }

    @Test
    void hashIsDeterministicLowercaseHexSha256() {
        String token = tokens.newToken();
        assertThat(ActivationTokens.hash(token)).matches("[0-9a-f]{64}").isEqualTo(ActivationTokens.hash(token));
        assertThat(ActivationTokens.hash(token)).isNotEqualTo(ActivationTokens.hash(tokens.newToken()));
        // SHA-256("abc"), FIPS 180-2 test vector
        assertThat(ActivationTokens.hash("abc"))
                .isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
    }
}
