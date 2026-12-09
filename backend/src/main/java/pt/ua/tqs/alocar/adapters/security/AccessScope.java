package pt.ua.tqs.alocar.adapters.security;

import java.util.Optional;
import java.util.function.Function;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.tqs.alocar.application.Caller;
import pt.ua.tqs.alocar.domain.FranchiseRepository;
import pt.ua.tqs.alocar.domain.Hub;
import pt.ua.tqs.alocar.domain.HubRepository;
import pt.ua.tqs.alocar.domain.MaintenanceTicket;
import pt.ua.tqs.alocar.domain.MaintenanceTicketRepository;
import pt.ua.tqs.alocar.domain.Resident;
import pt.ua.tqs.alocar.domain.ResidentRepository;
import pt.ua.tqs.alocar.domain.Role;
import pt.ua.tqs.alocar.domain.Scooter;
import pt.ua.tqs.alocar.domain.ScooterAlertRepository;
import pt.ua.tqs.alocar.domain.ScooterRepository;
import pt.ua.tqs.alocar.domain.Subfleet;
import pt.ua.tqs.alocar.domain.SubfleetRepository;
import pt.ua.tqs.alocar.domain.Use;
import pt.ua.tqs.alocar.domain.UseRepository;

/**
 * BR12: decides whether the caller's role and scope (franchise, subfleet or own id) cover a
 * resource. Used from {@code @PreAuthorize("@scope.xxx(authentication, ...)")}.
 *
 * <p>For scopes resolved by looking the resource up (its franchise or subfleet), a resource that does
 * not exist is let through when the role may use that kind of resource, so the service answers 404;
 * a resource that exists in another franchise or subfleet is denied (403). The difference between 403
 * and 404 therefore tells a caller whether an id exists; existence is not hidden. Scopes that compare an id
 * directly with the caller's own (a MANAGER in {@link #subfleet}, a RESIDENT in {@link #resident})
 * give 403 for an id that does not exist, like for any id that is not theirs; {@link #isResident}
 * also gives 403 when the token names no resident.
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
    private final MaintenanceTicketRepository tickets;
    private final ScooterAlertRepository alerts;

    public AccessScope(
            HubRepository hubs,
            SubfleetRepository subfleets,
            ScooterRepository scooters,
            UseRepository uses,
            ResidentRepository residents,
            FranchiseRepository franchises,
            MaintenanceTicketRepository tickets,
            ScooterAlertRepository alerts) {
        this.hubs = hubs;
        this.subfleets = subfleets;
        this.scooters = scooters;
        this.uses = uses;
        this.residents = residents;
        this.franchises = franchises;
        this.tickets = tickets;
        this.alerts = alerts;
    }

    public boolean isFranchisor(Authentication auth) {
        Caller account = account(auth);
        return account != null && account.role() == Role.FRANCHISOR;
    }

    /** FRANCHISEE of that franchise; a franchise that does not exist passes, so the service answers 404. */
    public boolean franchise(Authentication auth, Long franchiseId) {
        Caller account = account(auth);
        return account != null && isFranchisee(account) && franchiseId != null
                && (franchiseId.equals(account.franchiseId()) || !franchises.existsById(franchiseId));
    }

    public boolean readFranchise(Authentication auth, Long franchiseId) {
        return franchise(auth, franchiseId) || isFranchisor(auth);
    }

    public boolean subfleet(Authentication auth, Long subfleetId) {
        Caller account = account(auth);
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
        Caller account = account(auth);
        return account != null && franchiseeOwns(account, subfleetId, id -> subfleets.findById(id)
                .map(Subfleet::getFranchise).map(f -> f.getId()));
    }

    public boolean readSubfleet(Authentication auth, Long subfleetId) {
        return subfleet(auth, subfleetId) || isFranchisor(auth);
    }

    public boolean hub(Authentication auth, Long hubId) {
        Caller account = account(auth);
        if (account == null) {
            return false;
        }
        if (account.role() == Role.MANAGER) {
            return managesHub(account, hubId);
        }
        return franchiseeOwnsHub(account, hubId);
    }

    public boolean readHub(Authentication auth, Long hubId) {
        Caller account = account(auth);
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
        Caller account = account(auth);
        return account != null && franchiseeOwnsHub(account, hubId);
    }

    public boolean scooter(Authentication auth, Long scooterId) {
        Caller account = account(auth);
        return account != null && franchiseeOwns(account, scooterId, id -> scooters.findById(id)
                .map(Scooter::getHub).map(this::franchiseIdOf));
    }

    public boolean readScooter(Authentication auth, Long scooterId) {
        return scooter(auth, scooterId) || isFranchisor(auth);
    }

    public boolean transfer(Authentication auth, Long scooterId, Long targetHubId) {
        return scooter(auth, scooterId) && manageHub(auth, targetHubId);
    }

    /** US13: the franchisee of the franchise of the ticket's scooter closes it. */
    public boolean ticket(Authentication auth, Long ticketId) {
        Caller account = account(auth);
        return account != null && franchiseeOwns(account, ticketId, id -> tickets.findById(id)
                .map(t -> t.getScooter().getHub()).map(this::franchiseIdOf));
    }

    /**
     * US13: the ticket is read by whoever closes it, by the franchisor and by the manager of the
     * residence of its scooter. The resident who reported the fault does not read it.
     */
    public boolean readTicket(Authentication auth, Long ticketId) {
        Caller account = account(auth);
        if (account == null) {
            return false;
        }
        return switch (account.role()) {
            case FRANCHISOR -> true;
            case FRANCHISEE -> ticket(auth, ticketId);
            case MANAGER -> {
                if (account.subfleetId() == null || ticketId == null) {
                    yield false;
                }
                Optional<MaintenanceTicket> ticket = tickets.findById(ticketId);
                yield ticket.isEmpty()
                        || account.subfleetId().equals(subfleetIdOf(ticket.get().getScooter().getHub()));
            }
            case RESIDENT -> false;
        };
    }

    /**
     * US12: the franchisee of the franchise of the alert's scooter acts on the alert and sees the route
     * of a possible theft. The manager and the franchisor only read the alerts (lists).
     */
    public boolean alert(Authentication auth, Long alertId) {
        Caller account = account(auth);
        return account != null && franchiseeOwns(account, alertId, id -> alerts.findWithScooterById(id)
                .map(a -> a.getScooter().getHub()).map(this::franchiseIdOf));
    }

    /** US12: the franchisee of the use's hub declares its scooter lost and may waive the loss fine. */
    public boolean manageUse(Authentication auth, Long useId) {
        Caller account = account(auth);
        return account != null && franchiseeOwns(account, useId, id -> uses.findById(id)
                .map(Use::getHub).map(this::franchiseIdOf));
    }

    /** A RESIDENT token that names its resident; one without the residentId claim acts as nobody. */
    public boolean isResident(Authentication auth) {
        Caller account = account(auth);
        return account != null && account.role() == Role.RESIDENT && account.residentId() != null;
    }

    public boolean ownUse(Authentication auth, Long useId) {
        Caller account = account(auth);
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
        Caller account = account(auth);
        return account != null && franchiseeOwns(account, useId, id -> uses.findById(id)
                .map(Use::getHub).map(this::franchiseIdOf));
    }

    public boolean resident(Authentication auth, Long residentId) {
        Caller account = account(auth);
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

    private static Caller account(Authentication auth) {
        if (auth == null || !auth.isAuthenticated()) {
            return null;
        }
        try {
            return AuthenticatedAccount.from(auth);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static boolean isFranchisee(Caller account) {
        return account.role() == Role.FRANCHISEE && account.franchiseId() != null;
    }

    /**
     * FRANCHISEE only: true when the resource's franchise is the caller's, or when the resource
     * does not exist (the service answers 404).
     */
    private static boolean franchiseeOwns(
            Caller account, Long resourceId, Function<Long, Optional<Long>> franchiseOf) {
        if (!isFranchisee(account)) {
            return false;
        }
        if (resourceId == null) {
            return false;
        }
        return franchiseOf.apply(resourceId).map(account.franchiseId()::equals).orElseGet(() -> true);
    }

    private boolean franchiseeOwnsHub(Caller account, Long hubId) {
        if (!isFranchisee(account) || hubId == null) {
            return false;
        }
        Optional<Hub> hub = hubs.findById(hubId);
        return hub.isEmpty() || account.franchiseId().equals(franchiseIdOf(hub.get()));
    }

    private boolean managesHub(Caller account, Long hubId) {
        if (account.subfleetId() == null || hubId == null) {
            return false;
        }
        Optional<Hub> hub = hubs.findById(hubId);
        return hub.isEmpty() || account.subfleetId().equals(subfleetIdOf(hub.get()));
    }

    private boolean residentSubfleetMatches(Caller account, Hub hub) {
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
