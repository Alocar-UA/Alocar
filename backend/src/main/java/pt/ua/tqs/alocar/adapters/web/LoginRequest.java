package pt.ua.tqs.alocar.adapters.web;

/** BR12: email and password; missing values are refused like wrong ones (401). */
public record LoginRequest(String email, String password) {

    /** Keeps the password out of logs. */
    @Override
    public String toString() {
        return "LoginRequest[email=" + email + ", password=***]";
    }
}
