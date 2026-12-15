package pt.ua.tqs.alocar.application;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.tqs.alocar.domain.FranchiseRepository;
import pt.ua.tqs.alocar.domain.FranchiseTotals;
import pt.ua.tqs.alocar.domain.ReportPeriod;
import pt.ua.tqs.alocar.domain.SubfleetIndicatorsRepository;

/** UC7: the indicators each role sees in its scope: the franchise (US15) and the network (US17). */
@Service
@Transactional(readOnly = true)
public class IndicatorsService {

    private final FranchiseRepository franchiseRepository;
    private final SubfleetIndicatorsRepository indicatorsRepository;
    private final Clock clock;

    public IndicatorsService(
            FranchiseRepository franchiseRepository, SubfleetIndicatorsRepository indicatorsRepository, Clock clock) {
        this.franchiseRepository = franchiseRepository;
        this.indicatorsRepository = indicatorsRepository;
        this.clock = clock;
    }

    /**
     * US15: use, revenue, fines and pick-ups refused for lack of scooters of each subfleet of the
     * franchise, from {@code from} to {@code to} (days in the city's time zone; by default the month so
     * far).
     */
    public FranchiseIndicators ofFranchise(Long franchiseId, LocalDate from, LocalDate to) {
        ReportPeriod period = ReportPeriod.of(from, to, LocalDate.now(clock));
        if (!franchiseRepository.existsById(franchiseId)) {
            throw new NotFoundException("Franchise " + franchiseId + " not found");
        }
        ZoneId zone = clock.getZone();
        return new FranchiseIndicators(
                franchiseId,
                period,
                indicatorsRepository.findByFranchise(
                        franchiseId, period.start(zone), period.end(zone), clock.instant()));
    }

    /**
     * US17: each franchise of the network, by city, with its subfleets added up for the same period as
     * {@link #ofFranchise}. One query per franchise: the network has a handful of cities.
     */
    public NetworkIndicators ofNetwork(LocalDate from, LocalDate to) {
        ReportPeriod period = ReportPeriod.of(from, to, LocalDate.now(clock));
        ZoneId zone = clock.getZone();
        return new NetworkIndicators(
                period,
                franchiseRepository.findAllByOrderByCityAsc().stream()
                        .map(franchise -> FranchiseTotals.of(
                                franchise,
                                indicatorsRepository.findByFranchise(
                                        franchise.getId(), period.start(zone), period.end(zone), clock.instant())))
                        .toList());
    }
}
