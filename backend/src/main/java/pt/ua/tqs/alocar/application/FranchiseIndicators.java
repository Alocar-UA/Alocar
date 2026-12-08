package pt.ua.tqs.alocar.application;

import java.util.List;
import pt.ua.tqs.alocar.domain.ReportPeriod;
import pt.ua.tqs.alocar.domain.SubfleetIndicators;

/** UC7 / US15: the indicators of each subfleet of a franchise for a period, by subfleet name. */
public record FranchiseIndicators(Long franchiseId, ReportPeriod period, List<SubfleetIndicators> subfleets) {}
