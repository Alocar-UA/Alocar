package pt.ua.tqs.alocar.application;

/**
 * BR3: the scooter chosen is in use or in maintenance. Besides refusing the pick-up, it counts as a
 * request refused for lack of scooters (US15), so the use service records it before throwing.
 */
public class ScooterNotAvailableException extends BusinessRuleException {

    public ScooterNotAvailableException() {
        super("BR3", "A trotinete não está disponível");
    }
}
