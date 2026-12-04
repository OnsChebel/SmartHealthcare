package com.healthcare.rest;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Tests d'intégration de l'API REST : vraie application Spring + base H2,
 * appels HTTP simulés par MockMvc (aucun serveur à lancer).
 */
@SpringBootTest
class PatientPortalApiTest {

    @Autowired
    private WebApplicationContext context;

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).build();
    }

    @Test
    void listeDesCreneauxDisponibles() throws Exception {
        mvc.perform(get("/api/rest/creneaux").param("specialite", "Cardiologie"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].specialite").value("Cardiologie"))
                .andExpect(jsonPath("$[0].disponible").value(true));
    }

    @Test
    void reservationPuisDoubleReservationRefusee() throws Exception {
        String body = "{\"patientId\":\"P002\",\"creneauId\":\"CR-5\",\"motif\":\"Contrôle\"}";
        mvc.perform(post("/api/rest/rendez-vous").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.statut").value("CONFIRME"));

        mvc.perform(post("/api/rest/rendez-vous").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
    }

    @Test
    void cycleDeVieCompletDUnRendezVous() throws Exception {
        MvcResult res = mvc.perform(post("/api/rest/rendez-vous").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"patientId\":\"P004\",\"creneauId\":\"CR-10\"}"))
                .andExpect(status().isCreated()).andReturn();
        String id = extraireId(res.getResponse().getContentAsString());

        mvc.perform(put("/api/rest/rendez-vous/" + id).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"creneauId\":\"CR-11\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statut").value("MODIFIE"))
                .andExpect(jsonPath("$.creneauId").value("CR-11"));

        mvc.perform(delete("/api/rest/rendez-vous/" + id)).andExpect(status().isNoContent());
        mvc.perform(get("/api/rest/rendez-vous/" + id)).andExpect(jsonPath("$.statut").value("ANNULE"));
    }

    @Test
    void donneesInvalidesRenvoient400() throws Exception {
        mvc.perform(post("/api/rest/rendez-vous").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"patientId\":\"patient-1\",\"creneauId\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erreurs.patientId").exists())
                .andExpect(jsonPath("$.erreurs.creneauId").exists());
    }

    @Test
    void ressourceInconnueRenvoie404() throws Exception {
        mvc.perform(get("/api/rest/patients/P999")).andExpect(status().isNotFound());
    }

    @Test
    void unPatientNePeutPasLireLeDossierDUnAutre() throws Exception {
        mvc.perform(get("/api/rest/patients/P002").header("X-User-Role", "PATIENT").header("X-User-Id", "P001"))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/rest/patients/P001").header("X-User-Role", "PATIENT").header("X-User-Id", "P001"))
                .andExpect(status().isOk());
    }

    @Test
    void ordonnancesDuPatient() throws Exception {
        mvc.perform(get("/api/rest/patients/P001/ordonnances"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    void interventionCritiqueDeclencheUneAmbulance() throws Exception {
        mvc.perform(post("/api/rest/interventions").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"patientId\":\"P001\",\"priorite\":\"CRITIQUE\",\"motif\":\"Tachycardie\",\"alerteId\":\"ALT-1\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.type").value("AMBULANCE"))
                .andExpect(jsonPath("$.rendezVousId").exists());
    }

    @Test
    void uneAggravationNEnvoiePasUneDeuxiemeAmbulance() throws Exception {
        String corps = "{\"patientId\":\"P002\",\"priorite\":\"CRITIQUE\",\"motif\":\"Malaise\",\"alerteId\":\"ALT-A\"}";
        MvcResult premiere = mvc.perform(post("/api/rest/interventions").contentType(MediaType.APPLICATION_JSON)
                        .content(corps))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.reutilisee").value(false))
                .andReturn();
        String id = extraireId(premiere.getResponse().getContentAsString());

        mvc.perform(post("/api/rest/interventions").contentType(MediaType.APPLICATION_JSON)
                        .content(corps.replace("ALT-A", "ALT-B")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.reutilisee").value(true));

        mvc.perform(get("/api/rest/interventions?patientId=P002"))
                .andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void contratOpenApiPublie() throws Exception {
        mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.info.title").value("Smart Healthcare - Portail Patient (REST)"))
                .andExpect(jsonPath("$.paths['/api/rest/rendez-vous'].post").exists());
    }

    private static String extraireId(String json) {
        Matcher m = Pattern.compile("\"id\"\\s*:\\s*\"([^\"]+)\"").matcher(json);
        if (!m.find()) {
            throw new IllegalStateException("id absent : " + json);
        }
        return m.group(1);
    }
}
