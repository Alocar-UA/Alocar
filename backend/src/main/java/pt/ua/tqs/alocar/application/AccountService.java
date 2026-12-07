package pt.ua.tqs.alocar.application;

import jakarta.persistence.OptimisticLockException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Supplier;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.tqs.alocar.domain.Account;
import pt.ua.tqs.alocar.domain.AccountRepository;
import pt.ua.tqs.alocar.domain.Franchise;
import pt.ua.tqs.alocar.domain.FranchiseRepository;
import pt.ua.tqs.alocar.domain.Role;
import pt.ua.tqs.alocar.domain.SubfleetRepository;

/**
 * BR12 and US16 (minimal): the franchisor registers franchises and invites their holder, the
 * franchisee invites the manager of each subfleet, and the invited person sets a password with a
 * single-use activation link valid for 24 hours.
 *
 * <p>Re-inviting an account not yet activated issues a new link (the previous one stops working) and
 * may change its email; an active account is never re-invited.
 */
@Service
@Transactional
public class AccountService {

    public static final Duration ACTIVATION_VALIDITY = Duration.ofHours(24);

    public static final String CITY_TAKEN = "CITY_TAKEN";
    public static final String EMAIL_TAKEN = "EMAIL_TAKEN";
    public static final String ACCOUNT_ALREADY_ACTIVE = "ACCOUNT_ALREADY_ACTIVE";
    public static final String ACCOUNT_CHANGED = "ACCOUNT_CHANGED";

    private static final String CITY_TAKEN_MESSAGE = "Já existe uma franquia nesta cidade";
    private static final String EMAIL_TAKEN_MESSAGE = "Já existe uma conta com este email";
    private static final String ALREADY_ACTIVE_MESSAGE = "A conta já foi ativada";
    private static final String ACCOUNT_CHANGED_MESSAGE = "A conta foi alterada entretanto; tente de novo";

    /** A new franchise and the invitation of its holder (franchisee). */
    public record RegisteredFranchise(Franchise franchise, Invitation invitation) {}

    private final AccountRepository accounts;
    private final FranchiseRepository franchises;
    private final SubfleetRepository subfleets;
    private final PasswordPolicy passwordPolicy;
    private final PasswordEncoder passwordEncoder;
    private final ActivationTokens activationTokens;
    private final Clock clock;

    public AccountService(
            AccountRepository accounts,
            FranchiseRepository franchises,
            SubfleetRepository subfleets,
            PasswordPolicy passwordPolicy,
            PasswordEncoder passwordEncoder,
            ActivationTokens activationTokens,
            Clock clock) {
        this.accounts = accounts;
        this.franchises = franchises;
        this.subfleets = subfleets;
        this.passwordPolicy = passwordPolicy;
        this.passwordEncoder = passwordEncoder;
        this.activationTokens = activationTokens;
        this.clock = clock;
    }

    /** US16: a franchise in a new city, with its holder invited as franchisee. */
    public RegisteredFranchise registerFranchise(String city, String holderEmail) {
        Franchise franchise = new Franchise(city);
        if (franchises.existsByCityIgnoreCase(franchise.getCity())) {
            throw new BusinessRuleException(CITY_TAKEN, CITY_TAKEN_MESSAGE);
        }
        requireEmailFree(normalise(holderEmail));
        try {
            franchise = franchises.saveAndFlush(franchise);
        } catch (DataIntegrityViolationException e) {
            // Another request registered this city between the check and the insert.
            throw new BusinessRuleException(CITY_TAKEN, CITY_TAKEN_MESSAGE);
        }
        Long franchiseId = franchise.getId();
        Invitation invitation = invite(Optional.empty(), holderEmail, () ->
                Account.invitedFranchisee(franchiseId, holderEmail, clock.instant()));
        return new RegisteredFranchise(franchise, invitation);
    }

    /** Invites (or re-invites) the franchisee of a franchise that has no active one. */
    public Invitation inviteFranchisee(Long franchiseId, String email) {
        // Locked so two invitations for the same franchise run one after the other.
        franchises
                .findByIdForUpdate(franchiseId)
                .orElseThrow(() -> new NotFoundException("Franquia " + franchiseId + " não encontrada"));
        return invite(
                accounts.findByFranchiseIdAndRole(franchiseId, Role.FRANCHISEE),
                email,
                () -> Account.invitedFranchisee(franchiseId, email, clock.instant()));
    }

    /** Invites (or re-invites) the manager of a subfleet that has no active one. */
    public Invitation inviteManager(Long subfleetId, String email) {
        // Locked so two invitations for the same subfleet run one after the other.
        subfleets
                .findByIdForUpdate(subfleetId)
                .orElseThrow(() -> new NotFoundException("Subfrota " + subfleetId + " não encontrada"));
        return invite(
                accounts.findBySubfleetIdAndRole(subfleetId, Role.MANAGER),
                email,
                () -> Account.invitedManager(subfleetId, email, clock.instant()));
    }

    /**
     * Sets the first password with the activation link. An unknown, used or expired link, an account
     * already active, or a concurrent activation of the same account give the same {@link
     * ActivationLinkInvalidException}; a password the policy refuses leaves the link valid.
     */
    public void activate(String token, String password) {
        Instant now = clock.instant();
        Account account = Optional.ofNullable(token)
                .flatMap(t -> accounts.findByActivationTokenHash(ActivationTokens.hash(t)))
                .filter(a -> a.canActivateAt(now))
                .orElseThrow(ActivationLinkInvalidException::new);
        passwordPolicy.check(password);
        try {
            account.activate(passwordEncoder.encode(password), now);
        } catch (IllegalStateException e) {
            throw new ActivationLinkInvalidException();
        }
        try {
            // Flushed here so a concurrent change of the account (@Version) is caught in this method.
            accounts.saveAndFlush(account);
        } catch (ObjectOptimisticLockingFailureException | OptimisticLockException e) {
            throw new ActivationLinkInvalidException();
        }
    }

    private Invitation invite(Optional<Account> existing, String email, Supplier<Account> newAccount) {
        String normalised = normalise(email);
        Account account;
        if (existing.isPresent()) {
            account = existing.get();
            if (account.isActive()) {
                throw new BusinessRuleException(ACCOUNT_ALREADY_ACTIVE, ALREADY_ACTIVE_MESSAGE);
            }
            if (!account.getEmail().equals(normalised)) {
                requireEmailFree(normalised);
                account.changeInvitedEmail(normalised);
            }
        } else {
            requireEmailFree(normalised);
            account = newAccount.get();
        }
        String token = activationTokens.newToken();
        account.startActivation(ActivationTokens.hash(token), clock.instant().plus(ACTIVATION_VALIDITY));
        try {
            return new Invitation(accounts.saveAndFlush(account), token);
        } catch (ObjectOptimisticLockingFailureException | OptimisticLockException e) {
            // The account was activated or re-invited by another request since it was read (@Version).
            throw new BusinessRuleException(ACCOUNT_CHANGED, ACCOUNT_CHANGED_MESSAGE);
        } catch (DataIntegrityViolationException e) {
            // Another account took this email between the check and the insert.
            throw new BusinessRuleException(EMAIL_TAKEN, EMAIL_TAKEN_MESSAGE);
        }
    }

    private void requireEmailFree(String normalisedEmail) {
        if (accounts.existsByEmail(normalisedEmail)) {
            throw new BusinessRuleException(EMAIL_TAKEN, EMAIL_TAKEN_MESSAGE);
        }
    }

    private static String normalise(String email) {
        if (email == null || email.isBlank()) {
            throw new IllegalArgumentException("An invitation needs an email");
        }
        return email.strip().toLowerCase(Locale.ROOT);
    }
}
