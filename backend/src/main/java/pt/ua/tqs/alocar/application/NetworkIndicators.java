package pt.ua.tqs.alocar.application;

import java.util.List;
import pt.ua.tqs.alocar.domain.FranchiseTotals;
import pt.ua.tqs.alocar.domain.ReportPeriod;

/** UC7 / US17: every franchise of the network for a period, by city. */
public record NetworkIndicators(ReportPeriod period, List<FranchiseTotals> franchises) {}
