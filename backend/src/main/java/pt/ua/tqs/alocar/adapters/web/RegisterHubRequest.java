package pt.ua.tqs.alocar.adapters.web;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import pt.ua.tqs.alocar.domain.GeoPoint;

/**
 * US11: a new hub of the subfleet, with room for 0 to 50 scooters (the hub checks it again). US12: where
 * it is, for the map and the theft alerts; both coordinates or none.
 */
public record RegisterHubRequest(
        @NotBlank @Size(max = 100) String name,
        @NotBlank @Size(max = 50) String block,
        @NotNull
                @Min(value = 0, message = "A capacidade do hub não pode ser negativa")
                @Max(value = 50, message = "A capacidade do hub não pode passar de 50 trotinetes")
                Integer capacity,
        @DecimalMin(value = "-90", message = "A latitude tem de estar entre -90 e 90")
                @DecimalMax(value = "90", message = "A latitude tem de estar entre -90 e 90")
                Double latitude,
        @DecimalMin(value = "-180", message = "A longitude tem de estar entre -180 e 180")
                @DecimalMax(value = "180", message = "A longitude tem de estar entre -180 e 180")
                Double longitude) {

    @AssertTrue(message = "Indique a latitude e a longitude do hub, ou nenhuma das duas")
    @JsonIgnore
    public boolean isLocationComplete() {
        return (latitude == null) == (longitude == null);
    }

    /** Where the hub is, or null when it is not placed on the map. */
    GeoPoint location() {
        return latitude == null || longitude == null ? null : new GeoPoint(latitude, longitude);
    }
}
