package pt.ua.tqs.alocar.domain;

/**
 * What a payment is for: the duration chosen at pick-up (BR4), the late fine (BR8) or the fine for a
 * scooter declared lost (US12).
 */
public enum PaymentKind {
    USE,
    FINE,
    LOSS
}
