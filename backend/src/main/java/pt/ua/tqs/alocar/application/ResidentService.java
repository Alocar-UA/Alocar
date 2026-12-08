package pt.ua.tqs.alocar.application;

import java.time.Clock;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.tqs.alocar.domain.Account;
import pt.ua.tqs.alocar.domain.AccountRepository;
import pt.ua.tqs.alocar.domain.Resident;
import pt.ua.tqs.alocar.domain.ResidentRepository;
import pt.ua.tqs.alocar.domain.Subfleet;
import pt.ua.tqs.alocar.domain.SubfleetRepository;

/**
 * Use case UC1 (create an account through the residence's join link). BR12: the resident chooses
 * the password at sign-up; the resident and its login account are created in the same transaction.
 */
@Service
@Transactional
public class ResidentService {

    private static final String EMAIL_TAKEN_MESSAGE = "Já existe uma conta com este email";

    private final ResidentRepository residentRepository;
    private final SubfleetRepository subfleetRepository;
    private final AccountRepository accountRepository;
    private final PasswordPolicy passwordPolicy;
    private final PasswordEncoder passwordEncoder;
    private final Clock clock;

    public ResidentService(
            ResidentRepository residentRepository,
            SubfleetRepository subfleetRepository,
            AccountRepository accountRepository,
            PasswordPolicy passwordPolicy,
            PasswordEncoder passwordEncoder,
            Clock clock) {
        this.residentRepository = residentRepository;
        this.subfleetRepository = subfleetRepository;
        this.accountRepository = accountRepository;
        this.passwordPolicy = passwordPolicy;
        this.passwordEncoder = passwordEncoder;
        this.clock = clock;
    }

    /**
     * UC1 / US01: the new resident belongs to the subfleet of the join link (BR2) and logs in with
     * the chosen password (BR12). An email of another resident is refused by BR2; an email of any
     * other account (manager, franchisee, franchisor) by EMAIL_TAKEN.
     */
    public Resident signUp(String joinToken, String name, String email, String password) {
        Subfleet subfleet = subfleetRepository
                .findByJoinToken(joinToken)
                .orElseThrow(() -> new NotFoundException("Link de adesão inválido"));
        if (!subfleet.isJoinLinkActive()) {
            throw new JoinLinkDisabledException("O link de adesão foi desativado");
        }
        passwordPolicy.check(password);
        Resident resident = new Resident(name, email, subfleet);
        if (residentRepository.existsByEmail(resident.getEmail())) {
            throw new BusinessRuleException("BR2", EMAIL_TAKEN_MESSAGE);
        }
        if (accountRepository.existsByEmail(resident.getEmail())) {
            throw new BusinessRuleException(AccountService.EMAIL_TAKEN, EMAIL_TAKEN_MESSAGE);
        }
        try {
            resident = residentRepository.saveAndFlush(resident);
        } catch (DataIntegrityViolationException e) {
            // Another sign-up with this email committed between the check and the insert.
            throw new BusinessRuleException("BR2", EMAIL_TAKEN_MESSAGE);
        }
        try {
            accountRepository.saveAndFlush(Account.resident(
                    resident.getId(), resident.getEmail(), passwordEncoder.encode(password), clock.instant()));
        } catch (DataIntegrityViolationException e) {
            // Another account took this email between the check and the insert; the resident rolls back too.
            throw new BusinessRuleException(AccountService.EMAIL_TAKEN, EMAIL_TAKEN_MESSAGE);
        }
        return resident;
    }
}
