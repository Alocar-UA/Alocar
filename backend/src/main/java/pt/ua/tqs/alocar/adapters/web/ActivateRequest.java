package pt.ua.tqs.alocar.adapters.web;

/** BR12: the token of the activation link and the first password of the account. */
public record ActivateRequest(String token, String password) {

    /** Keeps the token and the password out of logs. */
    @Override
    public String toString() {
        return "ActivateRequest[token=***, password=***]";
    }
}
