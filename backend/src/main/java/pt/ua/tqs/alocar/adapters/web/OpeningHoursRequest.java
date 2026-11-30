package pt.ua.tqs.alocar.adapters.web;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.Set;

/**
 * US09: the days the hub opens and one window of hours for all of them, in blocks of 15 minutes. Both
 * times null means open all day on those days; all seven days without times means always open.
 */
public record OpeningHoursRequest(Set<DayOfWeek> openDays, LocalTime openingTime, LocalTime closingTime) {}
