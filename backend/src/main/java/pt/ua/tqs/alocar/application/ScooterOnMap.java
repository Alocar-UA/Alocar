package pt.ua.tqs.alocar.application;

import pt.ua.tqs.alocar.domain.Scooter;
import pt.ua.tqs.alocar.domain.ScooterPosition;

/** US12: a scooter on the live map, at its last reported position (null if it never reported). */
public record ScooterOnMap(Scooter scooter, ScooterPosition position) {}
