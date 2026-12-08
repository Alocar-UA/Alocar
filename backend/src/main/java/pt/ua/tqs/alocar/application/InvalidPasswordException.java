package pt.ua.tqs.alocar.application;

/** A password the policy refuses; the message says why, in Portuguese. */
public class InvalidPasswordException extends RuntimeException {

    public InvalidPasswordException(String message) {
        super(message);
    }
}
