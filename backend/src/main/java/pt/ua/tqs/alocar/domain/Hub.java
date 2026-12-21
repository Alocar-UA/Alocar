package pt.ua.tqs.alocar.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;

/**
 * A pick-up/return point for scooters of one subfleet. It opens on some days of the week (UC6), with
 * one optional window of hours that is the same on all those days. Without hours it is open all day on
 * its days; open every day without hours, it is always open.
 */
@Entity
@Table(name = "hubs")
public class Hub {

    /** US11: the most scooters a hub can hold. */
    public static final int MAX_CAPACITY = 50;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Unique within the franchise (US11), checked when the hub is registered. */
    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private String block;

    @Column(nullable = false)
    private int capacity;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "subfleet_id")
    private Subfleet subfleet;

    @Column(name = "opening_time")
    private LocalTime openingTime;

    @Column(name = "closing_time")
    private LocalTime closingTime;

    /** US12: where the hub is on the map; both null when it has not been placed (V17). */
    /**
     * US04: the id the fleet's telemetry gives to this hub, learned from a scooter parked here
     * ({@link HubRepository#learnFleetHubId}); null until then.
     */
    @Column(name = "fleet_hub_id", insertable = false, updatable = false)
    private String fleetHubId;

    @Column(name = "latitude")
    private Double latitude;

    @Column(name = "longitude")
    private Double longitude;

    @Convert(converter = DaysOfWeekConverter.class)
    @Column(name = "open_days", nullable = false)
    private Set<DayOfWeek> openDays = EnumSet.allOf(DayOfWeek.class);

    protected Hub() {
        // required by JPA
    }

    public Hub(String name, String block, int capacity) {
        this(name, block, capacity, null, null, null);
    }

    public Hub(
            String name,
            String block,
            int capacity,
            Subfleet subfleet,
            LocalTime openingTime,
            LocalTime closingTime) {
        if (capacity < 0) {
            throw new IllegalArgumentException("A capacidade do hub não pode ser negativa");
        }
        if (capacity > MAX_CAPACITY) {
            throw new IllegalArgumentException(
                    "A capacidade do hub não pode passar de " + MAX_CAPACITY + " trotinetes");
        }
        validateHours(openingTime, closingTime);
        this.name = name;
        this.block = block;
        this.capacity = capacity;
        this.subfleet = subfleet;
        this.openingTime = openingTime;
        this.closingTime = closingTime;
    }

    /**
     * US09: the residence manager sets the days the hub opens and, optionally, one window of hours in
     * blocks of 15 minutes. Invalid hours are refused and the current ones kept.
     */
    public void changeOpeningHours(Set<DayOfWeek> days, LocalTime openingTime, LocalTime closingTime) {
        if (days == null || days.isEmpty()) {
            throw new InvalidOpeningHoursException("O hub tem de abrir pelo menos um dia por semana");
        }
        validateHours(openingTime, closingTime);
        this.openDays = EnumSet.copyOf(days);
        this.openingTime = openingTime;
        this.closingTime = closingTime;
    }

    private static void validateHours(LocalTime openingTime, LocalTime closingTime) {
        if ((openingTime == null) != (closingTime == null)) {
            throw new InvalidOpeningHoursException("Indique a hora de abertura e a de fecho, ou nenhuma (aberto 24 horas)");
        }
        if (openingTime == null) {
            return;
        }
        if (!openingTime.isBefore(closingTime)) {
            throw new InvalidOpeningHoursException("A hora de abertura tem de ser antes da hora de fecho");
        }
        if (!isQuarterHour(openingTime) || !isQuarterHour(closingTime)) {
            throw new InvalidOpeningHoursException("As horas têm de ser em blocos de 15 minutos (por exemplo 07:00, 07:15, 07:30)");
        }
    }

    private static boolean isQuarterHour(LocalTime time) {
        return time.getMinute() % 15 == 0 && time.getSecond() == 0 && time.getNano() == 0;
    }

    /** US11: the capacity counts every scooter at the hub, whatever its state, except a retired one (US12). */
    public boolean hasRoomFor(long scootersAtHub) {
        return scootersAtHub < capacity;
    }

    /** BR1: both hubs belong to subfleets of the same franchise (the same city). */
    public boolean isInSameFranchiseAs(Hub other) {
        if (subfleet == null || other.subfleet == null) {
            return false;
        }
        Franchise mine = subfleet.getFranchise();
        Franchise theirs = other.subfleet.getFranchise();
        return mine == theirs || (mine.getId() != null && mine.getId().equals(theirs.getId()));
    }

    public boolean isAlwaysOpen() {
        return openingTime == null && openDays.size() == DayOfWeek.values().length;
    }

    /** BR3: open on its days, from the opening time (inclusive) to the closing time (exclusive). */
    public boolean isOpenAt(LocalDateTime time) {
        if (!openDays.contains(time.getDayOfWeek())) {
            return false;
        }
        LocalTime clock = time.toLocalTime();
        return openingTime == null || (!clock.isBefore(openingTime) && clock.isBefore(closingTime));
    }

    /**
     * BR5: a use from start to end stays within one opening period. With hours, it ends on the same day
     * by the closing time; without hours, every day it runs into must be an open day.
     */
    public boolean coversPeriod(LocalDateTime start, LocalDateTime end) {
        if (isAlwaysOpen()) {
            return true;
        }
        if (!isOpenAt(start)) {
            return false;
        }
        if (openingTime != null) {
            return end.toLocalDate().equals(start.toLocalDate()) && !end.toLocalTime().isAfter(closingTime);
        }
        LocalDate lastDay = end.toLocalTime().equals(LocalTime.MIDNIGHT)
                ? end.toLocalDate().minusDays(1)
                : end.toLocalDate();
        for (LocalDate day = start.toLocalDate(); !day.isAfter(lastDay); day = day.plusDays(1)) {
            if (!openDays.contains(day.getDayOfWeek())) {
                return false;
            }
        }
        return true;
    }

    /** US12 (BR10): places the hub on the map, or takes it off with null. */
    public void locateAt(GeoPoint position) {
        latitude = position == null ? null : position.latitude();
        longitude = position == null ? null : position.longitude();
    }

    /** US12: where the hub is, when it has been placed; its scooters raise theft alerts only then. */
    public Optional<GeoPoint> location() {
        return latitude == null || longitude == null
                ? Optional.empty()
                : Optional.of(new GeoPoint(latitude, longitude));
    }

    public String getFleetHubId() {
        return fleetHubId;
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getBlock() {
        return block;
    }

    public int getCapacity() {
        return capacity;
    }

    public Subfleet getSubfleet() {
        return subfleet;
    }

    public LocalTime getOpeningTime() {
        return openingTime;
    }

    public LocalTime getClosingTime() {
        return closingTime;
    }

    public Set<DayOfWeek> getOpenDays() {
        return Collections.unmodifiableSet(openDays);
    }
}
