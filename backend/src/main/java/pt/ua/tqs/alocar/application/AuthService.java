package pt.ua.tqs.alocar.application;

import java.util.Locale;
import java.util.UUID;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.tqs.alocar.domain.Account;
import pt.ua.tqs.alocar.domain.AccountRepository;
import pt.ua.tqs.alocar.domain.FranchiseRepository;
import pt.ua.tqs.alocar.domain.ResidentRepository;
import pt.ua.tqs.alocar.domain.SubfleetRepository;

/** BR12: login with email and password, and the account behind a token. */
@Service
@Transactional(readOnly = true)
public class AuthService {

    static final String NETWORK_SCOPE_NAME = "Rede Alocar";

    private final AccountRepository accounts;
    private final PasswordEncoder passwordEncoder;
    private final ResidentRepository residents;
    private final SubfleetRepository subfleets;
    private final FranchiseRepository franchises;

    /** Checked when there is no hash to check, so every failed login costs about the same time. */
    private final String dummyHash;

    public AuthService(
            AccountRepository accounts,
            PasswordEncoder passwordEncoder,
            ResidentRepository residents,
            SubfleetRepository subfleets,
            FranchiseRepository franchises) {
        this.accounts = accounts;
        this.passwordEncoder = passwordEncoder;
        this.residents = residents;
        this.subfleets = subfleets;
        this.franchises = franchises;
        this.dummyHash = passwordEncoder.encode(UUID.randomUUID().toString());
    }

    /**
     * Returns the account when the password matches. An unknown email, an account not yet activated
     * and a wrong password all give the same {@link InvalidCredentialsException} (OWASP).
     */
    public Account login(String email, String password) {
        if (email == null || password == null) {
            throw new InvalidCredentialsException();
        }
        Account account = accounts.findByEmail(email.strip().toLowerCase(Locale.ROOT)).orElse(null);
        if (account == null || !account.isActive()) {
            passwordEncoder.matches(password, dummyHash);
            throw new InvalidCredentialsException();
        }
        if (!passwordEncoder.matches(password, account.getPasswordHash())) {
            throw new InvalidCredentialsException();
        }
        return account;
    }

    public Account account(Long accountId) {
        return accounts.findById(accountId).orElseThrow(() -> new NotFoundException("Conta não encontrada"));
    }

    /** What the account looks after: the resident's name, the subfleet, the franchise city or the network. */
    public String scopeName(Account account) {
        return switch (account.getRole()) {
            case RESIDENT -> residents.findById(account.getResidentId())
                    .orElseThrow(() -> new NotFoundException("Residente não encontrado"))
                    .getName();
            case MANAGER -> subfleets.findById(account.getSubfleetId())
                    .orElseThrow(() -> new NotFoundException("Subfrota não encontrada"))
                    .getName();
            case FRANCHISEE -> franchises.findById(account.getFranchiseId())
                    .orElseThrow(() -> new NotFoundException("Franquia não encontrada"))
                    .getCity();
            case FRANCHISOR -> NETWORK_SCOPE_NAME;
        };
    }
}
