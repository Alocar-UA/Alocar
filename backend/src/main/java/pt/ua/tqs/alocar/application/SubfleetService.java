package pt.ua.tqs.alocar.application;

import java.util.List;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.tqs.alocar.domain.Franchise;
import pt.ua.tqs.alocar.domain.FranchiseRepository;
import pt.ua.tqs.alocar.domain.Subfleet;
import pt.ua.tqs.alocar.domain.SubfleetRepository;

/**
 * Use case UC8 (manage the fleet and its subfleets), part of US10: the franchisee creates one
 * subfleet per client residence and manages its join link.
 *
 * <p>BR12 (the franchisee only manages subfleets of their own franchise) needs authentication and
 * is left to the authentication story. Creating and listing get the franchise in the URL; reading a
 * subfleet and changing its join link only get the subfleet, so there the check has to load the
 * subfleet and compare its franchise with the signed-in franchisee.
 */
@Service
@Transactional
public class SubfleetService {

    /** Rule code returned when the franchise already has a subfleet with that name. */
    public static final String NAME_TAKEN = "SUBFLEET_NAME_TAKEN";

    private static final String NAME_TAKEN_MESSAGE = "A franquia já tem uma subfrota com este nome";

    /** Unique constraint on (franchise_id, name), created by migration V8. */
    private static final String NAME_CONSTRAINT = "subfleets_franchise_name_key";

    private final FranchiseRepository franchiseRepository;
    private final SubfleetRepository subfleetRepository;

    public SubfleetService(FranchiseRepository franchiseRepository, SubfleetRepository subfleetRepository) {
        this.franchiseRepository = franchiseRepository;
        this.subfleetRepository = subfleetRepository;
    }

    /** Creates the subfleet of a client residence; it starts with an active join link. */
    public Subfleet create(Long franchiseId, String name) {
        Franchise franchise = franchiseRepository
                .findById(franchiseId)
                .orElseThrow(() -> new NotFoundException("Franchise " + franchiseId + " not found"));
        Subfleet subfleet = new Subfleet(franchise, name);
        if (subfleetRepository.existsByFranchiseIdAndName(franchiseId, subfleet.getName())) {
            throw new BusinessRuleException(NAME_TAKEN, NAME_TAKEN_MESSAGE);
        }
        try {
            return subfleetRepository.saveAndFlush(subfleet);
        } catch (DataIntegrityViolationException e) {
            if (!violates(e, NAME_CONSTRAINT)) {
                throw e;
            }
            // Another request created a subfleet with this name between the check and the insert.
            throw new BusinessRuleException(NAME_TAKEN, NAME_TAKEN_MESSAGE);
        }
    }

    /** The subfleets of a franchise, by name. */
    @Transactional(readOnly = true)
    public List<Subfleet> list(Long franchiseId) {
        if (!franchiseRepository.existsById(franchiseId)) {
            throw new NotFoundException("Franchise " + franchiseId + " not found");
        }
        return subfleetRepository.findByFranchiseIdOrderByNameAsc(franchiseId);
    }

    /** Replaces the join link with a new, active one; the previous link stops working. */
    public Subfleet generateJoinLink(Long subfleetId) {
        Subfleet subfleet = lockedSubfleet(subfleetId);
        subfleet.generateJoinLink();
        return subfleet;
    }

    /** Refuses new accounts through the join link; residents who already joined keep their account. */
    public void disableJoinLink(Long subfleetId) {
        lockedSubfleet(subfleetId).disableJoinLink();
    }

    @Transactional(readOnly = true)
    public Subfleet get(Long subfleetId) {
        return subfleetRepository.findById(subfleetId).orElseThrow(() -> subfleetNotFound(subfleetId));
    }

    /**
     * Reads the subfleet with a row lock, so a second change to its join link waits for the first and
     * starts from what it saved (otherwise a disable could write back the token a new link replaced).
     */
    private Subfleet lockedSubfleet(Long subfleetId) {
        return subfleetRepository.findByIdForUpdate(subfleetId).orElseThrow(() -> subfleetNotFound(subfleetId));
    }

    /** Whether the database refused the change because of this constraint (and not another failure). */
    private static boolean violates(DataIntegrityViolationException e, String constraint) {
        for (Throwable cause = e; cause != null; cause = cause.getCause()) {
            if (cause instanceof ConstraintViolationException violation) {
                return constraint.equalsIgnoreCase(violation.getConstraintName());
            }
        }
        return false;
    }

    private static NotFoundException subfleetNotFound(Long subfleetId) {
        return new NotFoundException("Subfleet " + subfleetId + " not found");
    }
}
