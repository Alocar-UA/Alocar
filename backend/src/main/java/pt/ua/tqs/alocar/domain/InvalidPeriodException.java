package pt.ua.tqs.alocar.domain;

/** US15: the period asked for the indicators ends before it starts. The API answers it with 400. */
public class InvalidPeriodException extends IllegalArgumentException {

    public InvalidPeriodException(String message) {
        super(message);
    }
}
