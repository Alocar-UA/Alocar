package pt.ua.tqs.alocar.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * One city of the Alocar network, run by a franchisee with one fleet split into subfleets (Product
 * Specs, section 3.1). Registering a franchise and its owner is US16; for now franchises come from
 * the database seed.
 */
@Entity
@Table(name = "franchises")
public class Franchise {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String city;

    protected Franchise() {
        // required by JPA
    }

    public Franchise(String city) {
        if (city == null || city.isBlank()) {
            throw new IllegalArgumentException("A franchise needs a city");
        }
        this.city = city.strip();
    }

    public Long getId() {
        return id;
    }

    public String getCity() {
        return city;
    }
}
