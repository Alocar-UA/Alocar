package pt.ua.tqs.alocar.domain;

/** Outcome of the charge at the payment gateway; a declined fine stays owed. */
public enum PaymentStatus {
    PAID,
    DECLINED,
    /** US12: the loss fine given back because the scooter came back intact. */
    REFUNDED,
    /** US12: the loss fine the resident still owed (declined), cancelled because the scooter came back intact. */
    WAIVED
}
