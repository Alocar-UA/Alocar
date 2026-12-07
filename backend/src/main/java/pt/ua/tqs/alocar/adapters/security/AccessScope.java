package pt.ua.tqs.alocar.adapters.security;

import java.util.Optional;
import java.util.function.Function;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.tqs.alocar.domain.FranchiseRepository;
import pt.ua.tqs.alocar.domain.Hub;
import pt.ua.tqs.alocar.domain.HubRepository;
import pt.ua.tqs.alocar.domain.Resident;
import pt.ua.tqs.alocar.domain.ResidentRepository;
import pt.ua.tqs.alocar.domain.Role;
import pt.ua.tqs.alocar.domain.Scooter;
import pt.ua.tqs.alocar.domain.ScooterRepository;
import pt.ua.tqs.alocar.domain.Subfleet;
import pt.ua.tqs.alocar.domain.SubfleetRepository;
import pt.ua.tqs.alocar.domain.Use;
import pt.ua.tqs.alocar.domain.UseRepository;

/**
 * BR12: decides whether the caller's role and scope (franchise, subfleet or own id) cover a
 * resource. Used from {@code @PreAuthorize("@scope.xxx(authentication, ...)")}.
 *
 * <p>A resource that does not exist is let through when the role may use that kind of resource, so
 * the service answers 404; otherwise it is denied (403), which does not reveal that it exists.
 */
@Component("scope")
@Transactional(readOnly = true)
public class AccessScope {

    /** Id that matches no franchise: a hub without subfleet is not in anyone's scope. */
    private static final Long NONE = -1L;

    private final HubRepository hubs;
    private final SubfleetRepository subfleets;
    private final ScooterRepository scooters;
    private final UseRepository uses;
    private final ResidentRepository residents;
    private final FranchiseRepository franchises;

    public AccessScope(
            HubRepository hubs,
            SubfleetRepository subfleets,
            ScooterRepository scooters,
            UseRepository uses,
            ResidentRepository residents,
            FranchiseRepository franchises) {
        this.hubs = hubs;
        this.subfleets = subfleets;
        this.scooters = scooters;
        this.uses = uses;
        this.residents = residents;
        this.franchises = franchises;
    }

    public boolean isFranchisor(Authentication auth) {
        AuthenticatedAccount account = account(auth);
        return account != null && account.role() == Role.FRANCHISOR;
    }

    /** FRANCHISEE of that franchise; a franchise that does not exist passes, so the service answers 404. */
    public boolean franchise(Authentication auth, Long franchiseId) {
        AuthenticatedAccount account = account(auth);
        return account != null && isFranchisee(account) && franchiseId != null
                && (franchiseId.equals(account.franchiseId()) || !franchises.existsById(franchiseId));
    }

    public boolean readFranchise(Authentication auth, Long franchiseId) {
        return franchise(auth, franchiseId) || isFranchisor(auth);
    }

    public boolean subfleet(Authentication auth, Long subfleetId) {
        AuthenticatedAccount account = account(auth);
        if (account == null) {
            return false;
        }
        if (account.role() == Role.MANAGER) {
            return subfleetId != null && subfleetId.equals(account.subfleetId());
        }
        return franchiseeOwns(account, subfleetId, id -> subfleets.findById(id).map(Subfleet::getFranchise)
                .map(f -> f.getId()));
    }

    public boolean manageSubfleet(Authentication auth, Long subfleetId) {
        AuthenticatedAccount account = account(auth);
        return account != null && franchiseeOwns(account, subfleetId, id -> subfleets.findById(id)
                .map(Subfleet::getFranchise).map(f -> f.getId()));
    }

    public boolean readSubfleet(Authentication auth, Long subfleetId) {
        return subfleet(auth, subfleetId) || isFranchisor(auth);
    }

    public boolean hub(Authentication auth, Long hubId) {
        AuthenticatedAccount account = account(auth);
        if (account == null) {
            return false;
        }
        if (account.role() == Role.MANAGER) {
            return managesHub(account, hubId);
        }
        return franchiseeOwnsHub(account, hubId);
    }

    public boolean readHub(Authentication auth, Long hubId) {
        AuthenticatedAccount account = account(auth);
        if (account == null) {
            return false;
        }
        return switch (account.role()) {
            case FRANCHISOR -> true;
            case MANAGER -> managesHub(account, hubId);
            case FRANCHISEE -> franchiseeOwnsHub(account, hubId);
            case RESIDENT -> {
                Optional<Hub> hub = hubId == null ? Optional.empty() : hubs.findById(hubId);
                yield hub.isEmpty() || residentSubfleetMatches(account, hub.get());
            }
        };
    }

    public boolean manageHub(Authentication auth, Long hubId) {
        AuthenticatedAccount account = account(auth);
        return account != null && franchiseeOwnsHub(account, hubId);
    }

    public boolean scooter(Authentication auth, Long scooterId) {
        AuthenticatedAccount account = account(auth);
        return account != null && franchiseeOwns(account, scooterId, id -> scooters.findById(id)
                .map(Scooter::getHub).map(this::franchiseIdOf));
    }

    public boolean readScooter(Authentication auth, Long scooterId) {
        return scooter(auth, scooterId) || isFranchisor(auth);
    }

    public boolean transfer(Authentication auth, Long scooterId, Long targetHubId) {
        return scooter(auth, scooterId) && manageHub(auth, targetHubId);
    }

    /** A RESIDENT token that names its resident; one without the residentId claim acts as nobody. */
    public boolean isResident(Authentication auth) {
        AuthenticatedAccount account = account(auth);
        return account != null && account.role() == Role.RESIDENT && account.residentId() != null;
    }

    public boolean ownUse(Authentication auth, Long useId) {
        AuthenticatedAccount account = account(auth);
        if (account == null || account.role() != Role.RESIDENT) {
            return false;
        }
        Optional<Use> use = useId == null ? Optional.empty() : uses.findById(useId);
        return use.isEmpty() || (use.get().getResident() != null
                && use.get().getResident().getId().equals(account.residentId()));
    }

    public boolean readUse(Authentication auth, Long useId) {
        if (ownUse(auth, useId)) {
            return true;
        }
        AuthenticatedAccount account = account(auth);
        return account != null && franchiseeOwns(account, useId, id -> uses.findById(id)
                .map(Use::getHub).map(this::franchiseIdOf));
    }

    public boolean resident(Authentication auth, Long residentId) {
        AuthenticatedAccount account = account(auth);
        if (account == null) {
            return false;
        }
        if (account.role() == Role.RESIDENT) {
            return residentId != null && residentId.equals(account.residentId());
        }
        return franchiseeOwns(account, residentId, id -> residents.findById(id)
                .map(Resident::getSubfleet).map(s -> s.getFranchise()).map(f -> f.getId()));
    }

    // --- helpers ---

    private static AuthenticatedAccount account(Authentication auth) {
        if (auth == null || !auth.isAuthenticated()) {
            return null;
        }
        try {
            return AuthenticatedAccount.from(auth);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static boolean isFranchisee(AuthenticatedAccount account) {
        return account.role() == Role.FRANCHISEE && account.franchiseId() != null;
    }

    /**
     * FRANCHISEE only: true when the resource's franchise is the caller's, or when the resource
     * does not exist (the service answers 404).
     */
    private static boolean franchiseeOwns(
            AuthenticatedAccount account, Long resourceId, Function<Long, Optional<Long>> franchiseOf) {
        if (!isFranchisee(account)) {
            return false;
        }
        if (resourceId == null) {
            return false;
        }
        return franchiseOf.apply(resourceId).map(account.franchiseId()::equals).orElseGet(() -> true);
    }

    private boolean franchiseeOwnsHub(AuthenticatedAccount account, Long hubId) {
        if (!isFranchisee(account) || hubId == null) {
            return false;
        }
        Optional<Hub> hub = hubs.findById(hubId);
        return hub.isEmpty() || account.franchiseId().equals(franchiseIdOf(hub.get()));
    }

    private boolean managesHub(AuthenticatedAccount account, Long hubId) {
        if (account.subfleetId() == null || hubId == null) {
            return false;
        }
        Optional<Hub> hub = hubs.findById(hubId);
        return hub.isEmpty() || account.subfleetId().equals(subfleetIdOf(hub.get()));
    }

    private boolean residentSubfleetMatches(AuthenticatedAccount account, Hub hub) {
        Long subfleetId = subfleetIdOf(hub);
        return account.residentId() != null && subfleetId != null && residents.findById(account.residentId())
                .map(Resident::getSubfleet).map(Subfleet::getId).map(subfleetId::equals).orElse(false);
    }

    private Long franchiseIdOf(Hub hub) {
        Subfleet subfleet = hub.getSubfleet();
        return subfleet == null || subfleet.getFranchise() == null ? NONE : subfleet.getFranchise().getId();
    }

    private Long subfleetIdOf(Hub hub) {
        return hub.getSubfleet() == null ? null : hub.getSubfleet().getId();
    }
}
