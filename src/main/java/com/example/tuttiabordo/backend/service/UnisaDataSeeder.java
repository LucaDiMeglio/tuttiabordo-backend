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
import com.fasterxml.jackson.core.type.TypeReference;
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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Popola in modo idempotente il database all'avvio ({@link ApplicationRunner}) con il dataset
 * universitario UNISA (allineato 1:1 a {@code UnisaDatasetFactory} dell'app Android) e gli
 * account autista iniziali.
 * <p>
 * Sicurezza sui riavvii: viene eseguito solo dopo le migrazioni Flyway e controlla l'esistenza
 * dei record prima di inserire, così sui riavvii in produzione (MySQL Azure) non duplica dati
 * né sovrascrive eventuali modifiche operative già salvate. Inoltre aggiorna in modo idempotente
 * eventuali tracciati grezzi legacy (&lt; 50 punti) con i tracciati stradali reali OSRM.
 */
@Component
public class UnisaDataSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(UnisaDataSeeder.class);
    private static final int MIN_REAL_ROAD_PATH_POINTS = 50;

    // Tracciati stradali reali (OSRM/OpenStreetMap, tolleranza 5 m) in formato Google Encoded Polyline
    private static final Map<String, String> REAL_ROAD_POLYLINES = buildRoadPolylines();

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

    private static Map<String, String> buildRoadPolylines() {
        Map<String, String> map = new LinkedHashMap<>();
        map.put("11A", "ebgwFszcyATs@Ei@qCqAw@y@[m@DWo@w@a@h@?Pj@z@~A`A}CpOoF}BuSwYv@uBAY{CS_Df@a@SOs@sA_@gJmFYJy@vBi@DMf@cD?kDc@yGwBiAHsEjBgBPsDEw@SwBgByCS_@pEoG_A{DxBcAdDc@b@mFNuB_@}ICHVtAb@hBlB}@Tb@nARhDkBzKjB{KSiDc@oA|@UiBmBuAc@IWwA@sFhBuFbFgDbBg@e@G}BWo@oAq@{FnCa@?eCcBaDi@{FeCkAnAcAPcCWeDb@u@b@c@xAoClBkAlEJdCiB|BgByB}DaA{CaBaCoBoAKmAh@o@pARhDWhDwCvFi@hBgAjGu@|AgDz@wBgCaF}Ba@sAgEa@iDdAq@`A]~CoGdIKd@j@nAETeBs@Ic@n@oCbAyAbAy@?U_FpCsCtEMb@Bn@|CtBRj@AlB[|@e@XkALy@W_ATyGbEGYvBaB?Y}@n@wCXwAl@mBc@_CmBg@KiFzCoAWcBgBoBcAaAGmFrAu@~A}ARkAsA}Bu@wAf@{DFGiCa@wAcGuAmBoB{B_@[F_Bc@}@kCuG{CcBoDAYo@EeMqI{BcA_Ds@oCgCLkIiCTmEOoD_AoEuCWgD@kN_@qCUBSl@iAd@}@K[|@eDdCqC`BuA^?|@kASiJQyCa@gi@wM_C[_CDs@a@Qq@]_@Am@j@eKk@{NLyBrBsCxGp@`D]e@sLLiAs@ByEsAa@iBd@sCfAwLvBmQ`ByG}CaB_B_B]}CcCW{@mAk@SgGhA_@n@Kt@XfCG\\y@`@eE`Fq@XNjA[fDa@?WYE_Ds@wBsInF_@t@W~BcAbAYkAaPjK]oAJG");
        map.put("11R", "yozwFipgyAKF\\nA`PkKpDzLtHgIpAgLdAUnCuDr@O\\kA^MzFBvEc@`Aw@n@D~A~A|C`BaBxGwBlQgAvLe@rC`@hBrFtAp@vNaD\\yGq@sBrCMxBj@zNk@|IAbCJTr@XN|@~Ai@rBBjk@jNxC`@hJPjAR?}@tA_@fJeG?_@S?CZPF~CcATPLrAMzRrFlDnD~@lFLxI}@ZbHo@tFnFxBtLbIfArBZ~AzB^tCtAh@d@j@vB~Ab@ZGzB^lBnBbGtA`@vAFhCzDGvAg@|Bt@jArA|ASt@_BlFsA`AFnBbAbBfBnAVZE`EqCZCvCxBlBb@nB|@?qB~BS|@o@?XwB`BFXxGcE~@Ux@VjAMd@YZ}@@mBSk@}CuBCo@Lc@rCuE~EqC?TcAx@cAxAo@nCHb@dBr@DUk@oAJe@nGeI\\_Dp@aAhDeAfE`@`@rA`F|BvBfCfD{@t@}AfAkGh@iBvCwFViDSiDn@qAlAi@nAJ`CnBzC`B|D`AfBxBhB}BKeCjAmEnCmBb@yAt@c@dDc@bCVbAQjAoAzFdC`Dh@dCbB`@?zFoCnAp@Vn@F|Bf@d@fDcBtFcFrFiBvAAHVtAb@hBlB}@Tb@nARhDkBzKjB{KSiDc@oA|@UiBmBuAc@IW|IBtB^lFOb@c@bAeDbE}BdEn@jQ`EfGNjB|CbEhBxAbDdAhAvIxHdMtMfd@|M~EiT~AoDtBqGEi@qCqAq@q@a@u@DWg@u@i@f@j@lA~A`Am@pCfD`BZeA");
        map.put("17A", "yefwFyvfyAaGjNaB`KoBU_Al@eG~\\QjBk@dBkBhKaC|DSBm@eAg@l@l@hA~A`A}CpOoF}BmSkYGKv@uBAY{CS_Df@a@SOs@sA_@gJmFYJy@vBi@DMf@cD?kDc@yGwBiAHsEjBgBPsDEw@SwBgByCS_@pEoG_A{DxBcAdDc@b@mFNuB_@}ICHVtAb@hBlB}@Tb@nARhDkBzKjB{KSiDc@oA|@UiBmBuAc@IW|IBtB^lFOb@c@bAeDbE}BvBVfKbCH}@s@O\\}CjBnAdEF~BYjEiBaAuFYUyFDkEr@{CPgBIeJwEmCcJyAoCoEwGy@mBi@}DVaAd@Qz@f@TpBYtB}ApCgDlEqD`D}BtAqDbAm[hBeGAqDaAqMaGsCa@iE@sOhEc_@pD{OnB}Bt@sLfGwD`Aii@fBuIYeJ_CaIqEcEwD_S}UwGeGoE_DwGcDuEaBmMcCmvAqPuD]kIOaJh@qJhBkl@vT_DQuCyA{@oAM_B|@mG^iAh@St@ZjA|C~NuJ]oAJG");
        map.put("17R", "yozwFipgyAKF\\nA`PkKpDzLtHgIpAgL`AQrCyDj@MVvAWrKJjDlAnHZp@p@`@v@AhD_BrI?xDZlvArPvMfC`HjChKlGtGfGvUrXlEjD|HvDrGvApCRpOO|^qAzDaAlPeIxOkBz\\}CnDq@|G}BpCk@jE@lC^nM|FpDbAzCHl[qAzGwA`CuAjIaH|@Qr@DxBxAfBtCnAbGt@tL`A~AbADxBeBnB]zIb@rD}@lEYl@Rt@~DsEjB_EN_CKkCsByCS_@pEoG_A{DxBcAdDc@b@mFNuB_@}ICHVtAb@hBlB}@Tb@nARhDkBzKjB{KSiDc@oA|@UiBmBuAc@IW|IBtB^lFOb@c@jAkDrDsB|@BzUhFdBCjDV`BxCbEhBxAbDdAhAvIxHdMtMfd@|M~EiT~AoDtBqGEi@qCqAq@q@a@u@DWg@u@k@j@l@hA~A`Am@pCfD`BbC_IxDiPnEsWnRyd@aEuDS`@");
        map.put("23A", "owtwFaccyAVwAq@m@iDaB_Ds@oCgCLkIiCTmEOoD_AoEuCWgD@kN_@qCUBSl@iAd@}@K[|@eDdCqC`BuA^?|@kASiJQyCa@gi@wM_C[_CDs@a@Qq@]_@Am@j@eKk@{NLyBrBsCxGp@`D]e@sLLiAs@ByEsAa@iBd@sCfAwLvBmQ`ByG}CaB_B_B]}CcCW{@mAk@SgGhA_@n@Kt@XfCG\\y@`@eE`Fq@XNjA[fDa@?WYE_Ds@wBsInF_@t@W~BcAbAYkAaPjK]oAJG");
        map.put("23R", "yozwFipgyAKF\\nA`PkKpDzLtHgIpAgLdAUnCuDr@O\\kA^MzFBvEc@`Aw@n@D~A~A|C`BaBxGwBlQgAvLe@rC`@hBrFtAp@vNaD\\yGq@sBrCMxBj@zNk@|IBtCx@\\R`AzAm@rBBjk@jNxC`@hJPjAR?}@tA_@fJeG?_@S?CZPF~CcATPLrAMzRrFlDnD~@lFLxI}@ZbHo@tF`EzA~AjAWvA");
        map.put("83A", "k}twFksjxA_DGg@{@lCcV@wAiA}CFsAj@qBb@}@v@s@vHmEdB{BhHNZiHbAqv@`@yNA_Lj@oTj@kIrAyIk@Wz@qCeK_AwEcA_FCMoA_B_FAy@OQyAr@aEt@}MdFy@mGwBwHuByNiEcRgFsHiCiIZiQeImC_BaBwLwHoFmEqOeK}FsEEr@}AhE|JvDv@iDqIkGEr@yDtLsEgCsNeGqLgHkDQkCq@yAJoDnBqF`A_LzCkBRqHu@}F{CG_JScAs@yAw@s@aD_AeDoBRgLwKu@@tGVd@l@LEn@vCn@e@bCnFvBf@Qp@J`B{@{EeCbAog@KgDHy@UkAa@cIZwo@ViIb@_@fBI`Bs@x@i@ZmAIcYUsBwAeFR}Et@mHRaIsBcMMyCLqIO{BgDsLaAyAc@uAsAwAw@{BGo@L_Ai@{@q@kEuDoQ~AeIF{ETaC~@wCfC_Ei@aJgAkIDaC_@MsAeFiCkHsFeJ}BmFmDjEDNm@r@}@xBsAdBo@vDCrA^}EfBsCB`Qh@dA~BRrBoBm@_B@_@~IuHaD{E_DcHgDsDkAmClDgBl@gJXiBhEqH`@SxBKNQ^wC\\QvFWhAb@ZUOiCp@yKBsQ~@gV?aB_AyHDqCbB_K|GoFzA_Cr@sB\\wCz@iOnBoMp@aAh@HhB|E~NuJ]oAJG");
        map.put("83R", "yozwFipgyAKF\\nA_OtJyB{GSBw@pBoBnM{@hO]vCs@rB{A~B}GnFuAlHQhC@jDZbDAlA`@vAA|A}@hSCrQq@xKa@|As@\\wFV]P_@vCOPyBJa@RiEpHYhBm@fJ}DrB{@bBvC\\fDrDmDjEDNm@r@}@xBsAdBc@fBObD^}EfBsCB`QXx@d@TnNp@lDxIxDa@x@|GCtDe@jCcCtGU`CGzE_BdIxDvQf@lDRvDlAdCl@fChAd@`AxAfDrLNzBMbILfDrBbMS`I}AfQJRh@Jt@hCTrBHbY[lAy@h@aBr@wBP]v@IjC_@tt@x@pRo@fZwKu@@tGVd@l@LEn@vCn@e@bCnFvBjApFB~E~IfA|FzCpHt@bCYfKuCpFaAnDoBxAKjCp@jDPxOdJ~IlDhAaFrLnFzE~Av@iD|LlInFlEvLvH~A`BbMdEjEzClFdCxBMrDqC|EBfASxDoDxLoAh@Fb@`@MhMa@dACdFy@hIBfEh@hDBnEQr@XV\\s@fBIn@i@pBe@eCp]nAHrA_BIjFrCZ\\|AWrFuBIgE_AOtHjNi@`B\\sAxIk@jIk@nT@~Ka@xNcApv@o@dKc@fMFZnBpCvCfDdAvBh@fCPpE]lTS^a@Je\\eAS[hBmGm@_@}AE");
        return Collections.unmodifiableMap(map);
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (!properties.getSeed().isEnabled()) {
            return;
        }
        // Gli autisti vengono verificati singolarmente per username (idempotente ad ogni startup)
        seedDrivers();
        // La rete UNISA viene caricata solo su database vergine (prima esecuzione dopo Flyway V1)
        if (stopRepository.count() == 0) {
            seedNetwork();
            seedTrips();
            seedCrowdingReports();
            log.info("Dataset UNISA caricato: {} fermate, {} linee, {} corse, {} report storici",
                    stopRepository.count(), lineRepository.count(),
                    tripRepository.count(), crowdingReportRepository.count());
        } else {
            upgradeCoarseRoadPaths();
        }
    }

    /**
     * Aggiorna in modo idempotente le sole linee ancora provviste della vecchia spezzata grezza
     * (&lt; 50 punti) sostituendola con il tracciato stradale reale OSRM.
     */
    private void upgradeCoarseRoadPaths() {
        int upgraded = 0;
        for (BusLineEntity line : lineRepository.findAll()) {
            String encoded = REAL_ROAD_POLYLINES.get(line.getId());
            if (encoded == null) {
                continue;
            }
            if (countStoredPoints(line.getRoadPathJson()) < MIN_REAL_ROAD_PATH_POINTS) {
                try {
                    line.setRoadPathJson(objectMapper.writeValueAsString(PolylineDecoder.decode(encoded)));
                    lineRepository.save(line);
                    upgraded++;
                } catch (JsonProcessingException e) {
                    throw new IllegalStateException("Errore serializzazione tracciato reale " + line.getId(), e);
                }
            }
        }
        if (upgraded > 0) {
            log.info("Aggiornati {} tracciati stradali legacy con geometrie reali OSRM", upgraded);
        }
    }

    private int countStoredPoints(String roadPathJson) {
        if (roadPathJson == null || roadPathJson.isBlank()) {
            return 0;
        }
        try {
            List<GeoPointDto> pts = objectMapper.readValue(roadPathJson, new TypeReference<>() {});
            return pts == null ? 0 : pts.size();
        } catch (JsonProcessingException e) {
            return 0;
        }
    }

    /** Crea i due account autista dimostrativi con password cifrata in BCrypt se non ancora presenti. */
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
        // Secondo account utile per testare il conflitto di ownership (HTTP 409) tra due autisti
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
        BusStopEntity saConc = stop("SA_CONC", "Salerno - P.zza della Concordia", 40.6738, 14.7705);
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
                List.of(0, 4, 12, 18, 26, 29, 34, 38));

        // Linea 17
        saveBidirectionalLine(
                "17A", "17R", "17",
                "Salerno → Fisciano (diretta)", "Fisciano → Salerno (diretta)",
                "#D32F2F", 38,
                List.of(saTorr, saFs, saFrat, unisaFis),
                List.of(0, 5, 11, 24));

        // Linea 23
        saveBidirectionalLine(
                "23A", "23R", "23",
                "Baronissi → Fisciano", "Fisciano → Baronissi",
                "#2E7D32", 25,
                List.of(barFs, barCen, unisaBar, fisLan, unisaFis),
                List.of(0, 3, 7, 12, 17));

        // Linea 83
        saveBidirectionalLine(
                "83A", "83R", "83",
                "Nocera → Fisciano", "Fisciano → Nocera",
                "#7B1FA2", 32,
                List.of(nocInf, nocSup, rocFs, csgCen, mssFs, unisaFis),
                List.of(0, 6, 13, 19, 27, 34));
    }

    private void saveBidirectionalLine(String outboundId, String returnId, String code,
                                       String outboundName, String returnName,
                                       String colorHex, double speedKmh,
                                       List<BusStopEntity> stops, List<Integer> offsets) {
        saveLine(outboundId, code, outboundName, colorHex, speedKmh, stops, offsets,
                PolylineDecoder.decode(REAL_ROAD_POLYLINES.get(outboundId)));

        List<BusStopEntity> revStops = new ArrayList<>(stops);
        Collections.reverse(revStops);

        int total = offsets.get(offsets.size() - 1);
        List<Integer> revOffsets = new ArrayList<>(offsets.size());
        for (int i = offsets.size() - 1; i >= 0; i--) {
            revOffsets.add(total - offsets.get(i));
        }
        saveLine(returnId, code, returnName, colorHex, speedKmh, revStops, revOffsets,
                PolylineDecoder.decode(REAL_ROAD_POLYLINES.get(returnId)));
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
