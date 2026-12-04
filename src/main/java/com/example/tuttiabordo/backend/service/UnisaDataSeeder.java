package com.example.tuttiabordo.backend.service;

import com.example.tuttiabordo.backend.config.AppProperties;
import com.example.tuttiabordo.backend.dto.GeoPointDto;
import com.example.tuttiabordo.backend.model.BusLineEntity;
import com.example.tuttiabordo.backend.model.BusLineStopEntity;
import com.example.tuttiabordo.backend.model.BusStopEntity;
import com.example.tuttiabordo.backend.model.CrowdingLevel;
import com.example.tuttiabordo.backend.model.CrowdingReportEntity;
import com.example.tuttiabordo.backend.model.DriverEntity;
import com.example.tuttiabordo.backend.model.ScheduledTripEntity;
import com.example.tuttiabordo.backend.model.ServiceDays;
import com.example.tuttiabordo.backend.model.TripStatus;
import com.example.tuttiabordo.backend.repository.BusLineRepository;
import com.example.tuttiabordo.backend.repository.BusLineStopRepository;
import com.example.tuttiabordo.backend.repository.BusStopRepository;
import com.example.tuttiabordo.backend.repository.CrowdingReportRepository;
import com.example.tuttiabordo.backend.repository.DriverRepository;
import com.example.tuttiabordo.backend.repository.ScheduledTripRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Popola in modo idempotente il database all'avvio con il dataset universitario UNISA
 * (allineato 1:1 a {@code UnisaDatasetFactory} dell'app Android) e l'account autista iniziale.
 */
@Component
public class UnisaDataSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(UnisaDataSeeder.class);

    private final AppProperties properties;
    private final DriverRepository driverRepository;
    private final BusStopRepository stopRepository;
    private final BusLineRepository lineRepository;
    private final BusLineStopRepository lineStopRepository;
    private final ScheduledTripRepository tripRepository;
    private final CrowdingReportRepository crowdingReportRepository;
    private final PasswordEncoder passwordEncoder;
    private final ObjectMapper objectMapper;

    public UnisaDataSeeder(AppProperties properties,
                           DriverRepository driverRepository,
                           BusStopRepository stopRepository,
                           BusLineRepository lineRepository,
                           BusLineStopRepository lineStopRepository,
                           ScheduledTripRepository tripRepository,
                           CrowdingReportRepository crowdingReportRepository,
                           PasswordEncoder passwordEncoder,
                           ObjectMapper objectMapper) {
        this.properties = properties;
        this.driverRepository = driverRepository;
        this.stopRepository = stopRepository;
        this.lineRepository = lineRepository;
        this.lineStopRepository = lineStopRepository;
        this.tripRepository = tripRepository;
        this.crowdingReportRepository = crowdingReportRepository;
        this.passwordEncoder = passwordEncoder;
        this.objectMapper = objectMapper;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (!properties.getSeed().isEnabled()) {
            return;
        }
        seedDrivers();
        if (stopRepository.count() == 0) {
            seedNetwork();
            seedTrips();
            seedCrowdingReports();
            log.info("Dataset UNISA caricato: {} fermate, {} linee, {} corse, {} report storici",
                    stopRepository.count(), lineRepository.count(),
                    tripRepository.count(), crowdingReportRepository.count());
        }
    }

    private void seedDrivers() {
        String demoUser = properties.getSeed().getDemoDriverUsername();
        String demoPass = properties.getSeed().getDemoDriverPassword();
        if (driverRepository.findByUsernameIgnoreCase(demoUser).isEmpty()) {
            driverRepository.save(new DriverEntity(
                    "driver-1",
                    demoUser,
                    passwordEncoder.encode(demoPass),
                    "Autista UNISA 1",
                    true,
                    System.currentTimeMillis()));
        }
        if (driverRepository.findByUsernameIgnoreCase("autista2").isEmpty()) {
            driverRepository.save(new DriverEntity(
                    "driver-2",
                    "autista2",
                    passwordEncoder.encode(demoPass),
                    "Autista UNISA 2",
                    true,
                    System.currentTimeMillis()));
        }
    }

    private void seedNetwork() {
        BusStopEntity saConc = stop("SA_CONC", "Salerno - P.zza della Concordia", 40.6741, 14.7632);
        BusStopEntity saFs = stop("SA_FS", "Salerno - Stazione FS", 40.6757, 14.7726);
        BusStopEntity saTorr = stop("SA_TORR", "Salerno - Torrione", 40.6693, 14.7853);
        BusStopEntity saFrat = stop("SA_FRAT", "Salerno - Fratte", 40.6968, 14.7706);
        BusStopEntity pelCop = stop("PEL_COP", "Pellezzano - Coperchia", 40.7148, 14.7719);
        BusStopEntity barFs = stop("BAR_FS", "Baronissi - Stazione", 40.7437, 14.7667);
        BusStopEntity barCen = stop("BAR_CEN", "Baronissi - P.zza della Repubblica", 40.7466, 14.7706);
        BusStopEntity unisaBar = stop("UNISA_BAR", "Campus UNISA Baronissi (Medicina)", 40.7509, 14.7752);
        BusStopEntity fisLan = stop("FIS_LAN", "Fisciano - Lancusi", 40.7623, 14.7818);
        BusStopEntity unisaFis = stop("UNISA_FIS", "Campus UNISA Fisciano - Terminal Bus", 40.7731, 14.7893);
        BusStopEntity nocInf = stop("NOC_INF", "Nocera Inferiore - Stazione FS", 40.7447, 14.6413);
        BusStopEntity nocSup = stop("NOC_SUP", "Nocera Superiore - Centro", 40.7421, 14.6729);
        BusStopEntity rocFs = stop("ROC_FS", "Roccapiemonte - Stazione", 40.7612, 14.6927);
        BusStopEntity csgCen = stop("CSG_CEN", "Castel San Giorgio - Centro", 40.7811, 14.6991);
        BusStopEntity mssFs = stop("MSS_FS", "Mercato S. Severino - Stazione", 40.7862, 14.7558);

        stopRepository.saveAll(List.of(
                saConc, saFs, saTorr, saFrat, pelCop, barFs, barCen, unisaBar,
                fisLan, unisaFis, nocInf, nocSup, rocFs, csgCen, mssFs));

        // Linea 11
        saveBidirectionalLine(
                "11A", "11R", "11",
                "Salerno → Fisciano (via Baronissi)", "Fisciano → Salerno (via Baronissi)",
                "#1565C0", 22,
                List.of(saConc, saFs, saFrat, pelCop, barCen, unisaBar, fisLan, unisaFis),
                List.of(0, 4, 12, 18, 26, 29, 34, 38),
                List.of(
                        pt(saConc), p(40.6746, 14.7662), p(40.6752, 14.7695),
                        pt(saFs), p(40.6778, 14.7734), p(40.6815, 14.7731),
                        p(40.6860, 14.7720), p(40.6914, 14.7712), pt(saFrat),
                        p(40.7016, 14.7709), p(40.7068, 14.7714), p(40.7109, 14.7718),
                        pt(pelCop), p(40.7204, 14.7712), p(40.7265, 14.7703),
                        p(40.7330, 14.7694), p(40.7392, 14.7692), p(40.7434, 14.7698),
                        pt(barCen), p(40.7488, 14.7729),
                        pt(unisaBar), p(40.7540, 14.7774), p(40.7582, 14.7798),
                        pt(fisLan), p(40.7661, 14.7842), p(40.7700, 14.7870),
                        p(40.7721, 14.7885), pt(unisaFis)));

        // Linea 17
        saveBidirectionalLine(
                "17A", "17R", "17",
                "Salerno → Fisciano (diretta)", "Fisciano → Salerno (diretta)",
                "#D32F2F", 38,
                List.of(saTorr, saFs, saFrat, unisaFis),
                List.of(0, 5, 11, 24),
                List.of(
                        pt(saTorr), p(40.6708, 14.7815), p(40.6729, 14.7774),
                        p(40.6746, 14.7745), pt(saFs), p(40.6782, 14.7736),
                        p(40.6836, 14.7748), p(40.6898, 14.7732), pt(saFrat),
                        p(40.7024, 14.7740), p(40.7105, 14.7768), p(40.7195, 14.7782),
                        p(40.7296, 14.7791), p(40.7398, 14.7799), p(40.7492, 14.7812),
                        p(40.7575, 14.7830), p(40.7642, 14.7856), p(40.7695, 14.7884),
                        pt(unisaFis)));

        // Linea 23
        saveBidirectionalLine(
                "23A", "23R", "23",
                "Baronissi → Fisciano", "Fisciano → Baronissi",
                "#2E7D32", 25,
                List.of(barFs, barCen, unisaBar, fisLan, unisaFis),
                List.of(0, 3, 7, 12, 17),
                List.of(
                        pt(barFs), p(40.7449, 14.7684), pt(barCen),
                        p(40.7488, 14.7729), pt(unisaBar), p(40.7540, 14.7774),
                        p(40.7582, 14.7798), pt(fisLan), p(40.7661, 14.7842),
                        p(40.7700, 14.7870), pt(unisaFis)));

        // Linea 83
        saveBidirectionalLine(
                "83A", "83R", "83",
                "Nocera → Fisciano", "Fisciano → Nocera",
                "#7B1FA2", 32,
                List.of(nocInf, nocSup, rocFs, csgCen, mssFs, unisaFis),
                List.of(0, 6, 13, 19, 27, 34),
                List.of(
                        pt(nocInf), p(40.7440, 14.6512), p(40.7430, 14.6620),
                        pt(nocSup), p(40.7465, 14.6795), p(40.7534, 14.6865),
                        pt(rocFs), p(40.7678, 14.6948), p(40.7745, 14.6968),
                        pt(csgCen), p(40.7830, 14.7115), p(40.7852, 14.7250),
                        p(40.7865, 14.7405), pt(mssFs), p(40.7848, 14.7645),
                        p(40.7812, 14.7735), p(40.7772, 14.7820), p(40.7748, 14.7865),
                        pt(unisaFis)));
    }

    private void saveBidirectionalLine(String outboundId, String returnId, String code,
                                       String outboundName, String returnName,
                                       String colorHex, double speedKmh,
                                       List<BusStopEntity> stops, List<Integer> offsets,
                                       List<GeoPointDto> path) {
        saveLine(outboundId, code, outboundName, colorHex, speedKmh, stops, offsets, path);

        List<BusStopEntity> revStops = new ArrayList<>(stops);
        Collections.reverse(revStops);
        List<GeoPointDto> revPath = new ArrayList<>(path);
        Collections.reverse(revPath);

        int total = offsets.get(offsets.size() - 1);
        List<Integer> revOffsets = new ArrayList<>(offsets.size());
        for (int i = offsets.size() - 1; i >= 0; i--) {
            revOffsets.add(total - offsets.get(i));
        }
        saveLine(returnId, code, returnName, colorHex, speedKmh, revStops, revOffsets, revPath);
    }

    private void saveLine(String id, String code, String name, String colorHex, double speedKmh,
                          List<BusStopEntity> stops, List<Integer> offsets, List<GeoPointDto> path) {
        try {
            lineRepository.save(new BusLineEntity(
                    id, code, name, colorHex, speedKmh, objectMapper.writeValueAsString(path)));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Errore serializzazione seed linea " + id, e);
        }
        List<BusLineStopEntity> rels = new ArrayList<>(stops.size());
        for (int i = 0; i < stops.size(); i++) {
            rels.add(new BusLineStopEntity(id, i, stops.get(i).getId(), offsets.get(i)));
        }
        lineStopRepository.saveAll(rels);
    }

    private void seedTrips() {
        long now = System.currentTimeMillis();
        List<ScheduledTripEntity> trips = new ArrayList<>();
        addTrips(trips, "11A", "06:45", "18:45", 60, ServiceDays.DAILY, now);
        addTrips(trips, "11A", "07:15", "18:15", 60, ServiceDays.WEEKDAYS_AND_SATURDAY, now);
        addTrips(trips, "11R", "07:30", "19:30", 60, ServiceDays.DAILY, now);
        addTrips(trips, "11R", "08:00", "20:00", 60, ServiceDays.WEEKDAYS_AND_SATURDAY, now);

        addTrips(trips, "17A", "07:00", "12:00", 40, ServiceDays.WEEKDAYS_AND_SATURDAY, now);
        addTrips(trips, "17A", "07:20", "11:20", 40, ServiceDays.WEEKDAYS, now);
        addTrips(trips, "17A", "13:00", "18:00", 60, ServiceDays.WEEKDAYS_AND_SATURDAY, now);
        addTrips(trips, "17R", "11:00", "15:00", 40, ServiceDays.WEEKDAYS_AND_SATURDAY, now);
        addTrips(trips, "17R", "11:20", "14:40", 40, ServiceDays.WEEKDAYS, now);
        addTrips(trips, "17R", "16:00", "20:00", 30, ServiceDays.WEEKDAYS_AND_SATURDAY, now);

        addTrips(trips, "23A", "07:15", "19:15", 45, ServiceDays.WEEKDAYS_AND_SATURDAY, now);
        addTrips(trips, "23R", "08:00", "20:00", 45, ServiceDays.WEEKDAYS_AND_SATURDAY, now);

        addTrips(trips, "83A", "06:40", "17:40", 60, ServiceDays.WEEKDAYS_AND_SATURDAY, now);
        addTrips(trips, "83A", "07:10", "08:10", 30, ServiceDays.WEEKDAYS, now);
        addTrips(trips, "83R", "12:30", "20:30", 60, ServiceDays.WEEKDAYS_AND_SATURDAY, now);

        tripRepository.saveAll(trips);
    }

    private void seedCrowdingReports() {
        long now = System.currentTimeMillis();
        crowdingReportRepository.saveAll(List.of(
                report("17A", "07:40", CrowdingLevel.HIGH, now),
                report("17A", "08:00", CrowdingLevel.HIGH, now),
                report("17A", "08:20", CrowdingLevel.HIGH, now),
                report("17A", "08:40", CrowdingLevel.MEDIUM, now),
                report("17A", "14:00", CrowdingLevel.LOW, now),
                report("17A", "15:00", CrowdingLevel.LOW, now),
                report("11A", "07:45", CrowdingLevel.HIGH, now),
                report("11A", "08:15", CrowdingLevel.MEDIUM, now),
                report("11A", "12:15", CrowdingLevel.LOW, now),
                report("11A", "15:45", CrowdingLevel.LOW, now),
                report("23A", "08:00", CrowdingLevel.MEDIUM, now),
                report("23A", "08:45", CrowdingLevel.MEDIUM, now),
                report("83A", "07:10", CrowdingLevel.HIGH, now),
                report("83A", "07:40", CrowdingLevel.HIGH, now),
                report("83A", "09:40", CrowdingLevel.MEDIUM, now),
                report("17R", "13:00", CrowdingLevel.HIGH, now),
                report("17R", "13:20", CrowdingLevel.HIGH, now),
                report("17R", "17:00", CrowdingLevel.MEDIUM, now),
                report("17R", "19:00", CrowdingLevel.LOW, now),
                report("11R", "14:00", CrowdingLevel.MEDIUM, now),
                report("11R", "18:30", CrowdingLevel.LOW, now),
                report("83R", "13:30", CrowdingLevel.HIGH, now)));
    }

    private static BusStopEntity stop(String id, String name, double lat, double lng) {
        return new BusStopEntity(id, name, lat, lng);
    }

    private static GeoPointDto pt(BusStopEntity stop) {
        return new GeoPointDto(stop.getLatitude(), stop.getLongitude());
    }

    private static GeoPointDto p(double lat, double lng) {
        return new GeoPointDto(lat, lng);
    }

    private static void addTrips(List<ScheduledTripEntity> out, String lineId, String first,
                                 String last, int headway, ServiceDays days, long now) {
        for (int minute = parse(first); minute <= parse(last); minute += headway) {
            out.add(new ScheduledTripEntity(
                    tripId(lineId, minute), lineId, minute, days,
                    TripStatus.SCHEDULED, 0, "", null, null, now));
        }
    }

    private static CrowdingReportEntity report(String lineId, String hhmm, CrowdingLevel level, long now) {
        int minute = parse(hhmm);
        String id = "seed-" + tripId(lineId, minute);
        return new CrowdingReportEntity(id, id, lineId, minute, level, "", now);
    }

    private static String tripId(String lineId, int minute) {
        return String.format(Locale.ROOT, "%s-%02d%02d", lineId, minute / 60, minute % 60);
    }

    private static int parse(String hhmm) {
        String[] parts = hhmm.split(":");
        return Integer.parseInt(parts[0]) * 60 + Integer.parseInt(parts[1]);
    }
}
