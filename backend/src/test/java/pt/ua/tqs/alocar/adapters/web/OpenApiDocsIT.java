package pt.ua.tqs.alocar.adapters.web;

import static org.assertj.core.api.Assertions.assertThat;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import pt.ua.tqs.alocar.TestcontainersConfiguration;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class OpenApiDocsIT {

    @Autowired
    private MockMvcTester mvc;

    @Test
    void openApiDocumentDescribesTheHubsEndpoint() {
        assertThat(mvc.get().uri("/v3/api-docs"))
                .hasStatus(HttpStatus.OK)
                .bodyJson()
                .hasPathSatisfying("$.info.title", title -> assertThat(title).asString().isEqualTo("Alocar API"))
                .hasPathSatisfying("$.paths['/api/v1/hubs'].get", get -> assertThat(get).isNotNull());
    }

    /** BR12: every operation asks for the bearer JWT, except the public ones, which clear it. */
    @Test
    @Requirement("SCRUM-361")
    void openApiDocumentDeclaresTheBearerScheme() {
        assertThat(mvc.get().uri("/v3/api-docs"))
                .hasStatus(HttpStatus.OK)
                .bodyJson()
                .hasPathSatisfying("$.components.securitySchemes.bearer.type", type -> assertThat(type)
                        .asString().isEqualTo("http"))
                .hasPathSatisfying("$.components.securitySchemes.bearer.scheme", scheme -> assertThat(scheme)
                        .asString().isEqualTo("bearer"))
                .hasPathSatisfying("$.components.securitySchemes.bearer.bearerFormat", format -> assertThat(format)
                        .asString().isEqualTo("JWT"))
                .hasPathSatisfying("$.security[0].bearer", bearer -> assertThat(bearer).isNotNull())
                .hasPathSatisfying("$.paths['/api/v1/auth/login'].post.security", security -> assertThat(security)
                        .asList().isEmpty())
                .hasPathSatisfying("$.paths['/api/v1/activations'].post.security", security -> assertThat(security)
                        .asList().isEmpty())
                .hasPathSatisfying("$.paths['/api/v1/residents'].post.security", security -> assertThat(security)
                        .asList().isEmpty())
                .doesNotHavePath("$.paths['/api/v1/hubs'].get.security");
    }

    @Test
    void swaggerUiIsServed() {
        assertThat(mvc.get().uri("/swagger-ui/index.html")).hasStatus(HttpStatus.OK);
    }
}
