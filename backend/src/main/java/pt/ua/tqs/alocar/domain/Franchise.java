package pt.ua.tqs.alocar.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * One city of the Alocar network, run by a franchisee with one fleet split into subfleets (Product
 * Specs, section 3.1). The franchisor registers a franchise and invites its holder (US16, minimal
 * version in AccountService); the first ones come from the database seed.
 */
@Entity
@Table(name = "franchises")
public class Franchise {

    /** Highest rate or fine per minute a franchisee can set, in cents («proposta»: 100 €). */
    public static final long MAX_RATE_CENTS = 10_000;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String city;

    /** US14, BR4. Empty, like the fine, until the franchisee sets the rates of the city. */
    @Column(name = "rate_per_minute_cents")
    private Long ratePerMinuteCents;

    /** US14, BR8. */
    @Column(name = "fine_per_late_minute_cents")
    private Long finePerLateMinuteCents;

    protected Franchise() {
        // required by JPA
    }

    public Franchise(String city) {
        if (city == null || city.isBlank()) {
            throw new IllegalArgumentException("A franchise needs a city");
        }
        this.city = city.strip();
    }

    /** US14: the rate per minute (BR4) and the fine per late minute (BR8) of the uses that start from now on. */
    public void defineRates(long ratePerMinuteCents, long finePerLateMinuteCents) {
        requireValidRate(ratePerMinuteCents);
        requireValidRate(finePerLateMinuteCents);
        this.ratePerMinuteCents = ratePerMinuteCents;
        this.finePerLateMinuteCents = finePerLateMinuteCents;
    }

    /** The network tariff with the rates of this franchise, if it has set them. */
    public Tariff tariff(Tariff network) {
        if (ratePerMinuteCents == null || finePerLateMinuteCents == null) {
            return network;
        }
        return new Tariff(
                ratePerMinuteCents,
                finePerLateMinuteCents,
                network.fineThreshold(),
                network.minDurationMinutes(),
                network.maxDurationMinutes());
    }

    private static void requireValidRate(long cents) {
        if (cents < 0 || cents > MAX_RATE_CENTS) {
            throw new IllegalArgumentException("A rate must be between 0 and " + MAX_RATE_CENTS + " cents");
        }
    }

    public Long getId() {
        return id;
    }

    public String getCity() {
        return city;
    }
}
