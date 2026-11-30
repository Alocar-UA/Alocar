package pt.ua.tqs.alocar.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.util.UUID;

/**
 * The part of a city's fleet that serves one client residence or condominium. It belongs to the
 * franchise of that city (US10). Residents join it through its join link (US01, BR2).
 */
@Entity
@Table(name = "subfleets")
public class Subfleet {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "franchise_id")
    private Franchise franchise;

    /** Unique within the franchise (two cities may each have a "Residência Central"). */
    @Column(nullable = false)
    private String name;

    @Column(name = "join_token", nullable = false, unique = true)
    private String joinToken;

    @Column(name = "join_link_active", nullable = false)
    private boolean joinLinkActive;

    protected Subfleet() {
        // required by JPA
    }

    /** A new subfleet starts with an active join link, ready to send to the residence. */
    public Subfleet(Franchise franchise, String name) {
        if (franchise == null) {
            throw new IllegalArgumentException("A subfleet belongs to a franchise");
        }
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("A subfleet needs a name");
        }
        this.franchise = franchise;
        this.name = name.strip();
        generateJoinLink();
    }

    public Long getId() {
        return id;
    }

    public Franchise getFranchise() {
        return franchise;
    }

    public String getName() {
        return name;
    }

    public String getJoinToken() {
        return joinToken;
    }

    public boolean isJoinLinkActive() {
        return joinLinkActive;
    }

    /**
     * US10: replaces the join link with a new, active one. The previous link stops working, so a
     * link that reached the wrong people can be revoked without closing sign-up.
     */
    public void generateJoinLink() {
        this.joinToken = UUID.randomUUID().toString();
        this.joinLinkActive = true;
    }

    /** US10: nobody can create an account through the link any more; existing residents stay. */
    public void disableJoinLink() {
        this.joinLinkActive = false;
    }
}
