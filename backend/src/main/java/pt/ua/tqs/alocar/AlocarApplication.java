package pt.ua.tqs.alocar;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Alocar backend. The OpenAPI document declares the bearer (JWT) scheme as required on every
 * operation (BR12); the public ones (login, activation, sign-up) clear it with an empty
 * {@code @SecurityRequirements}.
 */
@SpringBootApplication
@OpenAPIDefinition(
        info = @Info(title = "Alocar API", version = "v1",
                description = "Shared light vehicles for residential condominiums"),
        security = @SecurityRequirement(name = "bearer"))
@SecurityScheme(name = "bearer", type = SecuritySchemeType.HTTP, scheme = "bearer", bearerFormat = "JWT")
public class AlocarApplication {

    public static void main(String[] args) {
        SpringApplication.run(AlocarApplication.class, args);
    }

}
