package pt.ua.tqs.alocar.adapters.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/** BR12: a valid token whose role or scope does not allow the request → 403 problem detail. */
@Component
public class ProblemAccessDeniedHandler implements AccessDeniedHandler {

    private final JsonMapper json;

    public ProblemAccessDeniedHandler(JsonMapper json) {
        this.json = json;
    }

    @Override
    public void handle(
            HttpServletRequest request, HttpServletResponse response, AccessDeniedException accessDeniedException)
            throws IOException {
        ProblemResponses.write(json, request, response, HttpStatus.FORBIDDEN, "Sem permissão para este recurso");
    }
}
