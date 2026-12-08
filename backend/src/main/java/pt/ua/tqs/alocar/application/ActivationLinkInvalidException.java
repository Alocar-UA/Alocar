package pt.ua.tqs.alocar.application;

/** BR12: an activation link that is unknown, already used or expired; the same answer for all three. */
public class ActivationLinkInvalidException extends RuntimeException {

    public ActivationLinkInvalidException() {
        super("O link de ativação é inválido ou expirou");
    }
}
