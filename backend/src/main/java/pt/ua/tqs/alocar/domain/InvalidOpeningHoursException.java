package pt.ua.tqs.alocar.domain;

/**
 * US09: the opening days or hours given for a hub are refused (no day, only one end, opening not before
 * closing, or not in blocks of 15 minutes). The API answers it with 400; other illegal arguments stay
 * server errors.
 */
public class InvalidOpeningHoursException extends IllegalArgumentException {

    public InvalidOpeningHoursException(String message) {
        super(message);
    }
}
