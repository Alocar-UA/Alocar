package pt.ua.tqs.alocar.application;

/** BR12: login refused. Same message for unknown email, account not activated and wrong password. */
public class InvalidCredentialsException extends RuntimeException {

    public InvalidCredentialsException() {
        super("Email ou password inválidos");
    }
}
