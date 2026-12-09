package pt.ua.tqs.alocar.adapters.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.util.ReflectionTestUtils;
import pt.ua.tqs.alocar.domain.Franchise;
import pt.ua.tqs.alocar.domain.FranchiseRepository;
import pt.ua.tqs.alocar.domain.GeoPoint;
import pt.ua.tqs.alocar.domain.Hub;
import pt.ua.tqs.alocar.domain.HubRepository;
import pt.ua.tqs.alocar.domain.MaintenancePolicy;
import pt.ua.tqs.alocar.domain.MaintenanceTicket;
import pt.ua.tqs.alocar.domain.MaintenanceTicketRepository;
import pt.ua.tqs.alocar.domain.Resident;
import pt.ua.tqs.alocar.domain.ResidentRepository;
import pt.ua.tqs.alocar.domain.Role;
import pt.ua.tqs.alocar.domain.Scooter;
import pt.ua.tqs.alocar.domain.ScooterAlert;
import pt.ua.tqs.alocar.domain.ScooterAlertRepository;
import pt.ua.tqs.alocar.domain.ScooterRepository;
import pt.ua.tqs.alocar.domain.ScooterStatus;
import pt.ua.tqs.alocar.domain.Subfleet;
import pt.ua.tqs.alocar.domain.SubfleetRepository;
import pt.ua.tqs.alocar.domain.Use;
import pt.ua.tqs.alocar.domain.UseRepository;

class AccessScopeTest {

    private static final long PORTO = 1L;
    private static final long AVEIRO = 2L;
    private static final long SUBFLEET_A = 10L; // Porto
    private static final long SUBFLEET_B = 11L; // Porto, same franchise
    private static final long SUBFLEET_C = 12L; // Aveiro
    private static final long HUB_A = 20L;
    private static final long HUB_B = 21L;
    private static final long HUB_C = 22L;
    private static final long SCOOTER_A = 30L;
    private static final long SCOOTER_C = 31L;
    private static final long RESIDENT_1 = 40L;
    private static final long RESIDENT_2 = 41L;
    private static final long USE_1 = 50L;
    private static final long TICKET_A = 60L; // scooter of hub A, Porto
    private static final long TICKET_C = 61L; // scooter of hub C, Aveiro
    private static final long ALERT_A = 70L; // scooter of hub A, Porto
    private static final long ALERT_C = 71L; // scooter of hub C, Aveiro
    private static final long MISSING = 999L;

    private final HubRepository hubs = mock(HubRepository.class);
    private final SubfleetRepository subfleets = mock(SubfleetRepository.class);
    private final ScooterRepository scooters = mock(ScooterRepository.class);
    private final UseRepository uses = mock(UseRepository.class);
    private final ResidentRepository residents = mock(ResidentRepository.class);
    private final FranchiseRepository franchises = mock(FranchiseRepository.class);
    private final MaintenanceTicketRepository tickets = mock(MaintenanceTicketRepository.class);
    private final ScooterAlertRepository alerts = mock(ScooterAlertRepository.class);
    private final AccessScope scope =
            new AccessScope(hubs, subfleets, scooters, uses, residents, franchises, tickets, alerts);

    private final Authentication franchiseePorto = token(Role.FRANCHISEE, null, null, PORTO);
    private final Authentication franchiseeAveiro = token(Role.FRANCHISEE, null, null, AVEIRO);
    private final Authentication managerA = token(Role.MANAGER, null, SUBFLEET_A, null);
    private final Authentication resident1 = token(Role.RESIDENT, RESIDENT_1, null, null);
    private final Authentication resident2 = token(Role.RESIDENT, RESIDENT_2, null, null);
    private final Authentication franchisor = token(Role.FRANCHISOR, null, null, null);

    @BeforeEach
    void data() {
        Franchise porto = withId(new Franchise("Porto"), PORTO);
        Franchise aveiro = withId(new Franchise("Aveiro"), AVEIRO);
        Subfleet a = withId(new Subfleet(porto, "A"), SUBFLEET_A);
        Subfleet b = withId(new Subfleet(porto, "B"), SUBFLEET_B);
        Subfleet c = withId(new Subfleet(aveiro, "C"), SUBFLEET_C);
        Hub hubA = withId(new Hub("Hub A", "1", 5, a, null, null), HUB_A);
        Hub hubB = withId(new Hub("Hub B", "1", 5, b, null, null), HUB_B);
        Hub hubC = withId(new Hub("Hub C", "1", 5, c, null, null), HUB_C);
        Scooter scooterA = withId(new Scooter("A-1", hubA, ScooterStatus.AVAILABLE), SCOOTER_A);
        Scooter scooterC = withId(new Scooter("C-1", hubC, ScooterStatus.AVAILABLE), SCOOTER_C);
        Resident r1 = withId(new Resident("R1", "r1@example.com", a), RESIDENT_1);
        Resident r2 = withId(new Resident("R2", "r2@example.com", c), RESIDENT_2);
        Use use = withId(new Use(r1, scooterA, Instant.parse("2026-01-01T10:00:00Z"), 30, 100), USE_1);
        MaintenancePolicy policy = new MaintenancePolicy(Duration.ofHours(48));
        Instant reported = Instant.parse("2026-01-01T10:00:00Z");
        MaintenanceTicket ticketA = withId(MaintenanceTicket.open(scooterA, "Pneu furado", reported, policy), TICKET_A);
        MaintenanceTicket ticketC = withId(MaintenanceTicket.open(scooterC, "Pneu furado", reported, policy), TICKET_C);

        when(subfleets.findById(SUBFLEET_A)).thenReturn(Optional.of(a));
        when(subfleets.findById(SUBFLEET_B)).thenReturn(Optional.of(b));
        when(subfleets.findById(SUBFLEET_C)).thenReturn(Optional.of(c));
        when(hubs.findById(HUB_A)).thenReturn(Optional.of(hubA));
        when(hubs.findById(HUB_B)).thenReturn(Optional.of(hubB));
        when(hubs.findById(HUB_C)).thenReturn(Optional.of(hubC));
        when(scooters.findById(SCOOTER_A)).thenReturn(Optional.of(scooterA));
        when(scooters.findById(SCOOTER_C)).thenReturn(Optional.of(scooterC));
        when(residents.findById(RESIDENT_1)).thenReturn(Optional.of(r1));
        when(residents.findById(RESIDENT_2)).thenReturn(Optional.of(r2));
        when(uses.findById(USE_1)).thenReturn(Optional.of(use));
        when(tickets.findById(TICKET_A)).thenReturn(Optional.of(ticketA));
        when(tickets.findById(TICKET_C)).thenReturn(Optional.of(ticketC));
        GeoPoint away = new GeoPoint(40.64, -8.65);
        when(alerts.findWithScooterById(ALERT_A))
                .thenReturn(Optional.of(withId(ScooterAlert.theft(scooterA, away, reported), ALERT_A)));
        when(alerts.findWithScooterById(ALERT_C))
                .thenReturn(Optional.of(withId(ScooterAlert.theft(scooterC, away, reported), ALERT_C)));
        when(alerts.findWithScooterById(MISSING)).thenReturn(Optional.empty());
        when(franchises.existsById(PORTO)).thenReturn(true);
        when(franchises.existsById(AVEIRO)).thenReturn(true);
        when(hubs.findById(MISSING)).thenReturn(Optional.empty());
        when(subfleets.findById(MISSING)).thenReturn(Optional.empty());
        when(scooters.findById(MISSING)).thenReturn(Optional.empty());
        when(uses.findById(MISSING)).thenReturn(Optional.empty());
        when(residents.findById(MISSING)).thenReturn(Optional.empty());
        when(tickets.findById(MISSING)).thenReturn(Optional.empty());
    }

    @Test
    void unauthenticatedOrNullIsDenied() {
        assertThat(scope.isFranchisor(null)).isFalse();
        assertThat(scope.hub(null, HUB_A)).isFalse();
        assertThat(scope.readHub(null, HUB_A)).isFalse();
    }

    @Nested
    class IsFranchisor {
        @Test
        void onlyFranchisor() {
            assertThat(scope.isFranchisor(franchisor)).isTrue();
            assertThat(scope.isFranchisor(franchiseePorto)).isFalse();
            assertThat(scope.isFranchisor(managerA)).isFalse();
            assertThat(scope.isFranchisor(resident1)).isFalse();
        }
    }

    @Nested
    class Franchises {
        @Test
        void franchiseeOfThatFranchise() {
            assertThat(scope.franchise(franchiseePorto, PORTO)).isTrue();
            assertThat(scope.franchise(franchiseeAveiro, PORTO)).isFalse();
            assertThat(scope.franchise(franchisor, PORTO)).isFalse();
            assertThat(scope.franchise(managerA, PORTO)).isFalse();
        }

        @Test
        void readFranchiseAlsoAllowsFranchisor() {
            assertThat(scope.readFranchise(franchiseePorto, PORTO)).isTrue();
            assertThat(scope.readFranchise(franchisor, PORTO)).isTrue();
            assertThat(scope.readFranchise(franchiseeAveiro, PORTO)).isFalse();
            assertThat(scope.readFranchise(resident1, PORTO)).isFalse();
        }

        /** A franchise that does not exist passes for a franchisee, so the service answers 404. */
        @Test
        void missingFranchisePassesForFranchiseeOnly() {
            assertThat(scope.franchise(franchiseePorto, MISSING)).isTrue();
            assertThat(scope.franchise(franchisor, MISSING)).isFalse();
            assertThat(scope.franchise(managerA, MISSING)).isFalse();
            assertThat(scope.franchise(resident1, MISSING)).isFalse();
            assertThat(scope.readFranchise(franchisor, MISSING)).isTrue();
        }
    }

    @Nested
    class Subfleets {
        @Test
        void franchiseeOfTheFranchiseOrManagerOfTheSubfleet() {
            assertThat(scope.subfleet(franchiseePorto, SUBFLEET_A)).isTrue();
            assertThat(scope.subfleet(franchiseePorto, SUBFLEET_B)).isTrue();
            assertThat(scope.subfleet(managerA, SUBFLEET_A)).isTrue();
        }

        @Test
        void otherFranchiseOrOtherSubfleetOrWrongRoleIsDenied() {
            assertThat(scope.subfleet(franchiseePorto, SUBFLEET_C)).isFalse();
            assertThat(scope.subfleet(franchiseeAveiro, SUBFLEET_A)).isFalse();
            assertThat(scope.subfleet(managerA, SUBFLEET_B)).isFalse();
            assertThat(scope.subfleet(resident1, SUBFLEET_A)).isFalse();
            assertThat(scope.subfleet(franchisor, SUBFLEET_A)).isFalse();
        }

        @Test
        void missingSubfleetPassesForFranchisee() {
            assertThat(scope.subfleet(franchiseePorto, MISSING)).isTrue();
            assertThat(scope.subfleet(resident1, MISSING)).isFalse();
        }

        @Test
        void manageSubfleetIsFranchiseeOnly() {
            assertThat(scope.manageSubfleet(franchiseePorto, SUBFLEET_B)).isTrue();
            assertThat(scope.manageSubfleet(franchiseeAveiro, SUBFLEET_B)).isFalse();
            assertThat(scope.manageSubfleet(managerA, SUBFLEET_A)).isFalse();
            assertThat(scope.manageSubfleet(franchiseePorto, MISSING)).isTrue();
            assertThat(scope.manageSubfleet(managerA, MISSING)).isFalse();
        }

        @Test
        void readSubfleetAlsoAllowsFranchisor() {
            assertThat(scope.readSubfleet(franchisor, SUBFLEET_C)).isTrue();
            assertThat(scope.readSubfleet(managerA, SUBFLEET_A)).isTrue();
            assertThat(scope.readSubfleet(managerA, SUBFLEET_B)).isFalse();
            assertThat(scope.readSubfleet(resident1, SUBFLEET_A)).isFalse();
        }
    }

    @Nested
    class Hubs {
        @Test
        void hubInScope() {
            assertThat(scope.hub(franchiseePorto, HUB_A)).isTrue();
            assertThat(scope.hub(franchiseePorto, HUB_B)).isTrue();
            assertThat(scope.hub(managerA, HUB_A)).isTrue();
        }

        @Test
        void gestorOfSubfleetACannotTouchHubOfSubfleetBSameFranchise() {
            assertThat(scope.hub(managerA, HUB_B)).isFalse();
            assertThat(scope.readHub(managerA, HUB_B)).isFalse();
        }

        @Test
        void otherFranchiseOrWrongRoleIsDenied() {
            assertThat(scope.hub(franchiseeAveiro, HUB_A)).isFalse();
            assertThat(scope.hub(resident1, HUB_A)).isFalse();
            assertThat(scope.hub(franchisor, HUB_A)).isFalse();
        }

        @Test
        void missingHubPassesForManagerAndFranchiseeOnly() {
            assertThat(scope.hub(franchiseePorto, MISSING)).isTrue();
            assertThat(scope.hub(managerA, MISSING)).isTrue();
            assertThat(scope.hub(resident1, MISSING)).isFalse();
        }

        @Test
        void readHubAllowsResidentOfTheSubfleetAndFranchisor() {
            assertThat(scope.readHub(resident1, HUB_A)).isTrue();
            assertThat(scope.readHub(resident1, HUB_B)).isFalse();
            assertThat(scope.readHub(resident2, HUB_A)).isFalse();
            assertThat(scope.readHub(franchisor, HUB_C)).isTrue();
            assertThat(scope.readHub(resident1, MISSING)).isTrue();
            assertThat(scope.readHub(franchisor, MISSING)).isTrue();
        }

        @Test
        void manageHubIsFranchiseeOfTheHubFranchise() {
            assertThat(scope.manageHub(franchiseePorto, HUB_B)).isTrue();
            assertThat(scope.manageHub(franchiseeAveiro, HUB_B)).isFalse();
            assertThat(scope.manageHub(managerA, HUB_A)).isFalse();
            assertThat(scope.manageHub(franchiseePorto, MISSING)).isTrue();
            assertThat(scope.manageHub(managerA, MISSING)).isFalse();
        }
    }

    @Nested
    class Scooters {
        @Test
        void scooterOfTheFranchisee() {
            assertThat(scope.scooter(franchiseePorto, SCOOTER_A)).isTrue();
            assertThat(scope.scooter(franchiseeAveiro, SCOOTER_A)).isFalse();
            assertThat(scope.scooter(managerA, SCOOTER_A)).isFalse();
            assertThat(scope.scooter(franchiseePorto, MISSING)).isTrue();
            assertThat(scope.scooter(resident1, MISSING)).isFalse();
        }

        @Test
        void readScooterAlsoAllowsFranchisor() {
            assertThat(scope.readScooter(franchisor, SCOOTER_C)).isTrue();
            assertThat(scope.readScooter(franchiseePorto, SCOOTER_C)).isFalse();
            assertThat(scope.readScooter(franchisor, MISSING)).isTrue();
        }

        @Test
        void transferWithinTheFranchise() {
            assertThat(scope.transfer(franchiseePorto, SCOOTER_A, HUB_B)).isTrue();
        }

        @Test
        void transferToHubOfAnotherFranchiseIsDenied() {
            assertThat(scope.transfer(franchiseePorto, SCOOTER_A, HUB_C)).isFalse();
        }

        @Test
        void transferOfScooterOfAnotherFranchiseIsDenied() {
            assertThat(scope.transfer(franchiseePorto, SCOOTER_C, HUB_A)).isFalse();
            assertThat(scope.transfer(managerA, SCOOTER_A, HUB_A)).isFalse();
        }

        @Test
        void transferWithMissingResourcesPassesForFranchisee() {
            assertThat(scope.transfer(franchiseePorto, MISSING, HUB_A)).isTrue();
            assertThat(scope.transfer(franchiseePorto, SCOOTER_A, MISSING)).isTrue();
        }
    }

    @Nested
    class Uses {
        /** BR12: only a resident token that names its resident starts a use. */
        @Test
        void isResidentNeedsTheResidentRoleAndItsId() {
            assertThat(scope.isResident(resident1)).isTrue();
            assertThat(scope.isResident(token(Role.RESIDENT, null, null, null))).isFalse();
            assertThat(scope.isResident(franchiseePorto)).isFalse();
            assertThat(scope.isResident(managerA)).isFalse();
            assertThat(scope.isResident(franchisor)).isFalse();
            assertThat(scope.isResident(null)).isFalse();
        }

        @Test
        void ownUseIsTheResidentsOnly() {
            assertThat(scope.ownUse(resident1, USE_1)).isTrue();
            assertThat(scope.ownUse(resident2, USE_1)).isFalse();
            assertThat(scope.ownUse(franchiseePorto, USE_1)).isFalse();
            assertThat(scope.ownUse(resident1, MISSING)).isTrue();
            assertThat(scope.ownUse(franchiseePorto, MISSING)).isFalse();
        }

        @Test
        void readUseAllowsOwnerAndFranchiseeOfTheHub() {
            assertThat(scope.readUse(resident1, USE_1)).isTrue();
            assertThat(scope.readUse(franchiseePorto, USE_1)).isTrue();
            assertThat(scope.readUse(franchiseeAveiro, USE_1)).isFalse();
            assertThat(scope.readUse(resident2, USE_1)).isFalse();
            assertThat(scope.readUse(managerA, USE_1)).isFalse();
            assertThat(scope.readUse(franchisor, USE_1)).isFalse();
            assertThat(scope.readUse(franchiseePorto, MISSING)).isTrue();
        }
    }

    /** US13: who reads and who closes a maintenance ticket, by the hub of its scooter. */
    @Nested
    class MaintenanceTickets {
        @Test
        void franchiseeOfTheTicketsFranchiseClosesIt() {
            assertThat(scope.ticket(franchiseePorto, TICKET_A)).isTrue();
            assertThat(scope.ticket(franchiseeAveiro, TICKET_A)).isFalse();
            assertThat(scope.ticket(managerA, TICKET_A)).isFalse();
            assertThat(scope.ticket(franchisor, TICKET_A)).isFalse();
            assertThat(scope.ticket(resident1, TICKET_A)).isFalse();
        }

        @Test
        void franchiseeFranchisorAndManagerOfTheResidenceReadIt() {
            assertThat(scope.readTicket(franchiseePorto, TICKET_A)).isTrue();
            assertThat(scope.readTicket(franchisor, TICKET_A)).isTrue();
            assertThat(scope.readTicket(managerA, TICKET_A)).isTrue();
            assertThat(scope.readTicket(franchiseeAveiro, TICKET_A)).isFalse();
            assertThat(scope.readTicket(managerA, TICKET_C)).isFalse();
        }

        /** The resident who reported the fault gets the ticket's address, but the ticket is not theirs to read. */
        @Test
        void residentDoesNotReadTickets() {
            assertThat(scope.readTicket(resident1, TICKET_A)).isFalse();
            assertThat(scope.readTicket(resident1, MISSING)).isFalse();
        }

        @Test
        void missingTicketPassesForTheRolesThatUseTickets() {
            assertThat(scope.ticket(franchiseePorto, MISSING)).isTrue();
            assertThat(scope.ticket(managerA, MISSING)).isFalse();
            assertThat(scope.readTicket(franchiseePorto, MISSING)).isTrue();
            assertThat(scope.readTicket(managerA, MISSING)).isTrue();
            assertThat(scope.readTicket(franchisor, MISSING)).isTrue();
        }
    }

    /** US12: only the franchisee of the scooter's franchise acts on its alerts and sees its route. */
    @Nested
    class Alerts {
        @Test
        @Requirement("SCRUM-100")
        void franchiseeOfTheScootersFranchiseActsOnTheAlert() {
            assertThat(scope.alert(franchiseePorto, ALERT_A)).isTrue();
            assertThat(scope.alert(franchiseeAveiro, ALERT_A)).isFalse();
            assertThat(scope.alert(franchiseeAveiro, ALERT_C)).isTrue();
            assertThat(scope.alert(managerA, ALERT_A)).isFalse();
            assertThat(scope.alert(franchisor, ALERT_A)).isFalse();
            assertThat(scope.alert(resident1, ALERT_A)).isFalse();
            assertThat(scope.alert(null, ALERT_A)).isFalse();
        }

        @Test
        @Requirement("SCRUM-100")
        void missingAlertPassesForTheFranchiseeOnly() {
            assertThat(scope.alert(franchiseePorto, MISSING)).isTrue();
            assertThat(scope.alert(managerA, MISSING)).isFalse();
        }
    }

    /** US12: a scooter not returned is declared lost, and its loss fine waived, by the franchisee of its hub. */
    @Nested
    class ScooterLoss {
        @Test
        @Requirement("SCRUM-100")
        void franchiseeOfTheUsesHubManagesItsLoss() {
            assertThat(scope.manageUse(franchiseePorto, USE_1)).isTrue();
            assertThat(scope.manageUse(franchiseeAveiro, USE_1)).isFalse();
            assertThat(scope.manageUse(resident1, USE_1)).isFalse();
            assertThat(scope.manageUse(managerA, USE_1)).isFalse();
            assertThat(scope.manageUse(franchisor, USE_1)).isFalse();
            assertThat(scope.manageUse(franchiseePorto, MISSING)).isTrue();
        }
    }

    @Nested
    class Residents {
        @Test
        void residentThemselvesOrFranchiseeOfTheirSubfleet() {
            assertThat(scope.resident(resident1, RESIDENT_1)).isTrue();
            assertThat(scope.resident(resident2, RESIDENT_1)).isFalse();
            assertThat(scope.resident(franchiseePorto, RESIDENT_1)).isTrue();
            assertThat(scope.resident(franchiseeAveiro, RESIDENT_1)).isFalse();
            assertThat(scope.resident(managerA, RESIDENT_1)).isFalse();
            assertThat(scope.resident(franchisor, RESIDENT_1)).isFalse();
        }

        @Test
        void missingResidentPassesForFranchisee() {
            assertThat(scope.resident(franchiseePorto, MISSING)).isTrue();
            assertThat(scope.resident(managerA, MISSING)).isFalse();
        }
    }

    private static Authentication token(Role role, Long residentId, Long subfleetId, Long franchiseId) {
        Jwt.Builder builder = Jwt.withTokenValue("t")
                .header("alg", "HS256")
                .subject("1")
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(60))
                .claim("role", role.name());
        if (residentId != null) {
            builder.claims(c -> c.put("residentId", residentId));
        }
        if (subfleetId != null) {
            builder.claims(c -> c.put("subfleetId", subfleetId));
        }
        if (franchiseId != null) {
            builder.claims(c -> c.put("franchiseId", franchiseId));
        }
        return new JwtAuthenticationToken(builder.build(), java.util.List.of());
    }

    private static <T> T withId(T entity, Long id) {
        ReflectionTestUtils.setField(entity, "id", id);
        return entity;
    }
}
