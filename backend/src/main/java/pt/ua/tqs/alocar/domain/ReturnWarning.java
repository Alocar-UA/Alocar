package pt.ua.tqs.alocar.domain;

/** US05 (UC3): what the resident is told about the time left in a use in progress. */
public enum ReturnWarning {
    /** The chosen time ends soon: return the scooter to avoid the fine. */
    ENDS_SOON,
    /** The chosen time is over and the scooter has not been returned yet. */
    LATE
}
