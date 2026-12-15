package com.example.tuttiabordo.backend;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Test di integrazione sul ciclo di vita delle corse lato autista.
 * Ogni test usa una corsa diversa per restare indipendente.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
class DriverTripApiTest {

    private static final String POSITION_JSON =
            "{\"latitude\":40.77,\"longitude\":14.79,\"bearing\":90}";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper mapper;

    private String bearer(String username) throws Exception {
        String body = mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"unisa\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return "Bearer " + mapper.readTree(body).get("token").asText();
    }

    @Test
    void startPositionEndFlow() throws Exception {
        String auth = bearer("autista");
        String trip = "11A-0745";

        mvc.perform(post("/api/v1/driver/trips/" + trip + "/start")
                        .header(HttpHeaders.AUTHORIZATION, auth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"));

        mvc.perform(put("/api/v1/driver/trips/" + trip + "/position")
                        .header(HttpHeaders.AUTHORIZATION, auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(POSITION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tripId").value(trip));

        mvc.perform(post("/api/v1/driver/trips/" + trip + "/end")
                        .header(HttpHeaders.AUTHORIZATION, auth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"));
    }

    @Test
    void startingCancelledTripReturns409() throws Exception {
        String auth = bearer("autista");
        String trip = "11R-0730";

        mvc.perform(post("/api/v1/driver/trips/" + trip + "/cancel")
                        .header(HttpHeaders.AUTHORIZATION, auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Guasto tecnico\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        mvc.perform(post("/api/v1/driver/trips/" + trip + "/start")
                        .header(HttpHeaders.AUTHORIZATION, auth))
                .andExpect(status().isConflict());
    }

    @Test
    void secondDriverCannotTakeActiveTrip() throws Exception {
        String trip = "23A-0715";

        mvc.perform(post("/api/v1/driver/trips/" + trip + "/start")
                        .header(HttpHeaders.AUTHORIZATION, bearer("autista")))
                .andExpect(status().isOk());

        mvc.perform(post("/api/v1/driver/trips/" + trip + "/start")
                        .header(HttpHeaders.AUTHORIZATION, bearer("autista2")))
                .andExpect(status().isConflict());
    }

    @Test
    void unknownTripReturns404() throws Exception {
        mvc.perform(post("/api/v1/driver/trips/NON-ESISTE/start")
                        .header(HttpHeaders.AUTHORIZATION, bearer("autista")))
                .andExpect(status().isNotFound());
    }

    @Test
    void cancelWithoutReasonReturns400() throws Exception {
        mvc.perform(post("/api/v1/driver/trips/83R-1230/cancel")
                        .header(HttpHeaders.AUTHORIZATION, bearer("autista"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void invalidLatitudeReturns400() throws Exception {
        mvc.perform(put("/api/v1/driver/trips/83A-0640/position")
                        .header(HttpHeaders.AUTHORIZATION, bearer("autista"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"latitude\":120,\"longitude\":14.79,\"bearing\":0}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void detourAlertWithoutDelayIsDeduplicatedAndClearedOnEndTrip() throws Exception {
        String auth = bearer("autista");
        String trip = "17A-0700";

        mvc.perform(post("/api/v1/driver/trips/" + trip + "/start")
                        .header(HttpHeaders.AUTHORIZATION, auth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"));

        String firstResponse = mvc.perform(post("/api/v1/driver/alerts")
                        .header(HttpHeaders.AUTHORIZATION, auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"lineId\":\"17A\",\"tripId\":\"" + trip
                                + "\",\"message\":\"Deviazione temporanea sul percorso\",\"delayMinutes\":0}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.tripId").value(trip))
                .andExpect(jsonPath("$.delayMinutes").value(0))
                .andReturn()
                .getResponse()
                .getContentAsString();
        String firstAlertId = mapper.readTree(firstResponse).get("id").asText();

        // Seconda segnalazione identica sulla stessa corsa: restituisce lo stesso avviso senza duplicati
        mvc.perform(post("/api/v1/driver/alerts")
                        .header(HttpHeaders.AUTHORIZATION, auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"lineId\":\"17A\",\"tripId\":\"" + trip
                                + "\",\"message\":\"Deviazione temporanea sul percorso\",\"delayMinutes\":0}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(firstAlertId));

        // Aggiunge anche un avviso di ritardo per verificare la pulizia completa a fine corsa
        mvc.perform(post("/api/v1/driver/alerts")
                        .header(HttpHeaders.AUTHORIZATION, auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"lineId\":\"17A\",\"tripId\":\"" + trip
                                + "\",\"message\":\"Ritardo accumulato (+20 min)\",\"delayMinutes\":20}"))
                .andExpect(status().isCreated());

        mvc.perform(post("/api/v1/driver/trips/" + trip + "/end")
                        .header(HttpHeaders.AUTHORIZATION, auth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"));

        // Dopo la fine della corsa non devono rimanere avvisi attivi legati a questo tripId
        mvc.perform(get("/api/v1/transit/alerts"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.tripId == '" + trip + "')]").isEmpty());
    }

    @Test
    void cancelForTomorrowDoesNotAffectTodayAndRestoreClearsCancellation() throws Exception {
        String auth = bearer("autista");
        String trip = "17A-0800";
        String tomorrow = java.time.LocalDate.now().plusDays(1).toString();

        // Cancella solo per domani: oggi la corsa resta SCHEDULED e avviabile
        mvc.perform(post("/api/v1/driver/trips/" + trip + "/cancel")
                        .header(HttpHeaders.AUTHORIZATION, auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Sciopero programmato\",\"serviceDate\":\"" + tomorrow + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SCHEDULED"))
                .andExpect(jsonPath("$.cancelledDates['" + tomorrow + "']").value("Sciopero programmato"));

        // Ripristino per domani rimuove la data da cancelledDates
        mvc.perform(post("/api/v1/driver/trips/" + trip + "/restore")
                        .header(HttpHeaders.AUTHORIZATION, auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"serviceDate\":\"" + tomorrow + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SCHEDULED"))
                .andExpect(jsonPath("$.cancelledDates['" + tomorrow + "']").doesNotExist());

        // Cancellazione per oggi e successivo ripristino per oggi
        String todayTrip = "17A-0840";
        String today = java.time.LocalDate.now().toString();
        mvc.perform(post("/api/v1/driver/trips/" + todayTrip + "/cancel")
                        .header(HttpHeaders.AUTHORIZATION, auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Guasto improvviso\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.cancelledDates['" + today + "']").value("Guasto improvviso"));

        mvc.perform(post("/api/v1/driver/trips/" + todayTrip + "/restore")
                        .header(HttpHeaders.AUTHORIZATION, auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"serviceDate\":\"" + today + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SCHEDULED"))
                .andExpect(jsonPath("$.cancellationReason").value(""))
                .andExpect(jsonPath("$.cancelledDates['" + today + "']").doesNotExist());

        // Dopo il ripristino non devono restare avvisi di cancellazione per todayTrip
        mvc.perform(get("/api/v1/transit/alerts"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.tripId == '" + todayTrip + "')]").isEmpty());
    }

    @Test
    void newerDelayReplacesOlderDelayAndCancellationReplacesPriorAlerts() throws Exception {
        String auth = bearer("autista");
        String trip = "17A-0920";

        mvc.perform(post("/api/v1/driver/trips/" + trip + "/start")
                        .header(HttpHeaders.AUTHORIZATION, auth))
                .andExpect(status().isOk());

        mvc.perform(post("/api/v1/driver/alerts")
                        .header(HttpHeaders.AUTHORIZATION, auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"lineId\":\"17A\",\"tripId\":\"" + trip
                                + "\",\"message\":\"Traffico intenso (+10 min)\",\"delayMinutes\":10}"))
                .andExpect(status().isCreated());

        mvc.perform(post("/api/v1/driver/alerts")
                        .header(HttpHeaders.AUTHORIZATION, auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"lineId\":\"17A\",\"tripId\":\"" + trip
                                + "\",\"message\":\"Ritardo accumulato (+20 min)\",\"delayMinutes\":20}"))
                .andExpect(status().isCreated());

        // Deve rimanere solo l'ultimo avviso di ritardo (+20 min)
        mvc.perform(get("/api/v1/transit/alerts"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.tripId == '" + trip + "')]", hasSize(1)))
                .andExpect(jsonPath("$[?(@.tripId == '" + trip + "')].delayMinutes", contains(20)));

        // Cancellando la corsa in ritardo deve restare solo l'avviso di cancellazione
        mvc.perform(post("/api/v1/driver/trips/" + trip + "/cancel")
                        .header(HttpHeaders.AUTHORIZATION, auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Guasto meccanico\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        mvc.perform(get("/api/v1/transit/alerts"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.tripId == '" + trip + "')]", hasSize(1)))
                .andExpect(jsonPath("$[?(@.tripId == '" + trip + "')].id", contains(startsWith("cancel-"))))
                .andExpect(jsonPath("$[?(@.tripId == '" + trip + "')].delayMinutes", contains(0)));
    }
}
