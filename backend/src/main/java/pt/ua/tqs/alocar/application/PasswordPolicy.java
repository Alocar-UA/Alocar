package pt.ua.tqs.alocar.application;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

/**
 * BR12 password rules (NIST SP 800-63B): 15 to 64 code points, at most 72 UTF-8 bytes (the BCrypt
 * limit, so nothing is ever truncated), no composition rules, and not a commonly used password.
 */
@Component
public class PasswordPolicy {

    public static final int MIN_LENGTH = 15;
    public static final int MAX_LENGTH = 64;
    public static final int MAX_BYTES = 72;

    private static final String BLOCKLIST = "security/common-passwords.txt";

    private final Set<String> blocklist;

    public PasswordPolicy(Set<String> blocklist) {
        this.blocklist = Set.copyOf(blocklist);
    }

    @Autowired
    public PasswordPolicy() {
        this(load());
    }

    public void check(String password) {
        if (password == null || password.codePointCount(0, password.length()) < MIN_LENGTH) {
            throw new InvalidPasswordException("A password tem de ter pelo menos " + MIN_LENGTH + " caracteres");
        }
        if (password.codePointCount(0, password.length()) > MAX_LENGTH) {
            throw new InvalidPasswordException("A password não pode ter mais de " + MAX_LENGTH + " caracteres");
        }
        if (password.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES) {
            throw new InvalidPasswordException("A password não pode ter mais de " + MAX_BYTES + " bytes");
        }
        if (blocklist.contains(password.toLowerCase(Locale.ROOT))) {
            throw new InvalidPasswordException("Esta password é demasiado comum; escolha outra");
        }
    }

    Set<String> blocklist() {
        return blocklist;
    }

    private static Set<String> load() {
        Set<String> entries = new HashSet<>();
        try (InputStream in = new ClassPathResource(BLOCKLIST).getInputStream();
                BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (!line.isBlank() && !line.startsWith("#")) {
                    entries.add(line.strip().toLowerCase(Locale.ROOT));
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read " + BLOCKLIST, e);
        }
        return entries;
    }
}
