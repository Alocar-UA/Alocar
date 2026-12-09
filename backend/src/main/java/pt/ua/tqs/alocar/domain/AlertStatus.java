package pt.ua.tqs.alocar.domain;

/** US12 (BR10): an alert is open until the franchisee (or the scooter coming back) closes it. */
public enum AlertStatus {
    OPEN,
    /** SPEEDING: the franchisee saw it and did nothing more. */
    DISMISSED,
    /** SPEEDING: the franchisee sent the scooter to maintenance (US13). */
    TICKET_OPENED,
    /** THEFT: the scooter came back to its hub, or the franchisee found it. */
    RECOVERED,
    /** THEFT: the franchisee gave the scooter up; it leaves the fleet. */
    LOST
}
