package pt.ua.tqs.alocar.application.port;

import java.time.Instant;

/**
 * A maintenance ticket opened by a fault report (US07, UC5).
 *
 * <p>TODO(US13, SCRUM-101): temporary value type. The Product Specs ticket also has a deadline
 * (prazo) and a state (open/closed); US13 adds them, together with the JPA entity and its migration
 * (V12 is free). If the entity replaces this record, update {@code FaultService},
 * {@code FaultReportResponse} and their tests.
 */
public record MaintenanceTicket(long id, long scooterId, String description, Instant openedAt) {}
