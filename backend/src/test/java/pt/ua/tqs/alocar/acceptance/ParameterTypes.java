package pt.ua.tqs.alocar.acceptance;

import io.cucumber.java.ParameterType;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.EnumSet;
import java.util.Set;
import pt.ua.tqs.alocar.domain.ScooterStatus;

public class ParameterTypes {

    /** A time of day such as 08:35. */
    @ParameterType("\\d{2}:\\d{2}")
    public LocalTime hora(String value) {
        return LocalTime.parse(value);
    }

    /** A date such as 23/11/2026. */
    @ParameterType("\\d{2}/\\d{2}/\\d{4}")
    public LocalDate data(String value) {
        return LocalDate.parse(value, DateTimeFormatter.ofPattern("dd/MM/yyyy"));
    }

    /** An amount such as 12,00 €, in cents. */
    @ParameterType("\\d+,\\d{2} €")
    public Long euros(String value) {
        return cents(value);
    }

    /** Converts 12,00 € to 1200 cents (also used for amounts in data tables). */
    static long cents(String value) {
        String[] parts = value.replace(" €", "").split(",");
        return Long.parseLong(parts[0]) * 100 + Long.parseLong(parts[1]);
    }

    /** A day of the week such as sábado or segunda-feira. */
    @ParameterType("segunda-feira|terça-feira|quarta-feira|quinta-feira|sexta-feira|sábado|domingo")
    public DayOfWeek dia(String value) {
        return switch (value) {
            case "segunda-feira" -> DayOfWeek.MONDAY;
            case "terça-feira" -> DayOfWeek.TUESDAY;
            case "quarta-feira" -> DayOfWeek.WEDNESDAY;
            case "quinta-feira" -> DayOfWeek.THURSDAY;
            case "sexta-feira" -> DayOfWeek.FRIDAY;
            case "sábado" -> DayOfWeek.SATURDAY;
            default -> DayOfWeek.SUNDAY;
        };
    }

    /** The days a hub opens (US09), e.g. "de segunda a sexta". */
    @ParameterType("de segunda a sexta|aos fins de semana|todos os dias|em nenhum dia")
    public Set<DayOfWeek> dias(String value) {
        return switch (value) {
            case "de segunda a sexta" -> EnumSet.range(DayOfWeek.MONDAY, DayOfWeek.FRIDAY);
            case "aos fins de semana" -> EnumSet.of(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY);
            case "todos os dias" -> EnumSet.allOf(DayOfWeek.class);
            default -> EnumSet.noneOf(DayOfWeek.class);
        };
    }

    @ParameterType("disponível|em uso|em manutenção|em possível roubo|retirada")
    public ScooterStatus estado(String value) {
        return switch (value) {
            case "disponível" -> ScooterStatus.AVAILABLE;
            case "em uso" -> ScooterStatus.IN_USE;
            case "em possível roubo" -> ScooterStatus.POSSIBLE_THEFT;
            case "retirada" -> ScooterStatus.RETIRED;
            default -> ScooterStatus.MAINTENANCE;
        };
    }
}
