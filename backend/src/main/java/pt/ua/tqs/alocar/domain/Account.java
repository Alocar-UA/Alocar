package pt.ua.tqs.alocar.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Locale;

/**
 * BR12: a login account. Its role fixes the scope: a resident, a subfleet (manager), a franchise
 * (franchisee) or the whole network (franchisor). Invited accounts have no password until activated.
 */
@Entity
@Table(name = "accounts")
public class Account {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String email;

    @Column(name = "password_hash")
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Role role;

    @Column(name = "resident_id")
    private Long residentId;

    @Column(name = "subfleet_id")
    private Long subfleetId;

    @Column(name = "franchise_id")
    private Long franchiseId;

    @Column(name = "activation_token_hash")
    private String activationTokenHash;

    @Column(name = "activation_expires_at")
    private Instant activationExpiresAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected Account() {
        // required by JPA
    }

    private Account(String email, Role role, Instant now) {
        this.email = email.strip().toLowerCase(Locale.ROOT);
        this.role = role;
        this.createdAt = now;
    }

    public static Account resident(Long residentId, String email, String passwordHash, Instant now) {
        Account account = new Account(email, Role.RESIDENT, now);
        account.residentId = residentId;
        account.passwordHash = passwordHash;
        return account;
    }

    public static Account invitedManager(Long subfleetId, String email, Instant now) {
        Account account = new Account(email, Role.MANAGER, now);
        account.subfleetId = subfleetId;
        return account;
    }

    public static Account invitedFranchisee(Long franchiseId, String email, Instant now) {
        Account account = new Account(email, Role.FRANCHISEE, now);
        account.franchiseId = franchiseId;
        return account;
    }

    /** Issues a new single-use activation link, replacing any previous one. */
    public void startActivation(String tokenHash, Instant expiresAt) {
        this.activationTokenHash = tokenHash;
        this.activationExpiresAt = expiresAt;
    }

    /**
     * Sends the invitation of an account not yet activated to another email (re-invitation). An
     * active account keeps its email.
     */
    public void changeInvitedEmail(String email) {
        if (isActive()) {
            throw new IllegalStateException("An active account is not re-invited");
        }
        this.email = email.strip().toLowerCase(Locale.ROOT);
    }

    public boolean canActivateAt(Instant now) {
        return activationTokenHash != null && activationExpiresAt != null && now.isBefore(activationExpiresAt);
    }

    /** Sets the first password and consumes the activation link. */
    public void activate(String passwordHash, Instant now) {
        if (!canActivateAt(now)) {
            throw new IllegalStateException("The activation link is missing or expired");
        }
        this.passwordHash = passwordHash;
        this.activationTokenHash = null;
        this.activationExpiresAt = null;
    }

    /** Gives a demonstration account seeded without password the configured demo password. */
    public void applyDemoPassword(String passwordHash) {
        if (isActive()) {
            throw new IllegalStateException("The account already has a password");
        }
        this.passwordHash = passwordHash;
    }

    public boolean isActive() {
        return passwordHash != null;
    }

    public Long getId() {
        return id;
    }

    public String getEmail() {
        return email;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public Role getRole() {
        return role;
    }

    public Long getResidentId() {
        return residentId;
    }

    public Long getSubfleetId() {
        return subfleetId;
    }

    public Long getFranchiseId() {
        return franchiseId;
    }

    /** SHA-256 (hex) of the current activation link; the link itself is never stored. */
    public String getActivationTokenHash() {
        return activationTokenHash;
    }

    public Instant getActivationExpiresAt() {
        return activationExpiresAt;
    }
}
