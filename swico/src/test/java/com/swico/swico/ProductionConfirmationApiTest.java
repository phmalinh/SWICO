package com.swico.swico;

import com.swico.swico.config.AppClock;
import com.swico.swico.entity.DailyProductionReport;
import com.swico.swico.entity.Role;
import com.swico.swico.entity.User;
import com.swico.swico.repository.DailyProductionReportRepository;
import com.swico.swico.repository.UserRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class ProductionConfirmationApiTest {
    @Autowired private MockMvc mvc;
    @Autowired private DailyProductionReportRepository reports;
    @Autowired private UserRepository users;
    @Autowired private EntityManager entityManager;
    @Autowired private com.swico.swico.service.ProductionReportService reportService;
    @Autowired private com.swico.swico.service.ProductionExportService exportService;
    @Autowired private com.fasterxml.jackson.databind.ObjectMapper mapper;
    private Long reportId;

    @BeforeEach
    void setup() {
        users.save(new User("confirm-leader", "encoded", "Confirmation Leader", Role.ROLE_LEADER, "A1", true));
        users.save(new User("confirm-operator", "encoded", "Confirmation Operator", Role.ROLE_OPERATOR, "A1", true));
        DailyProductionReport report = new DailyProductionReport();
        report.setReportDate(AppClock.today());
        report.setTotalOperatingMinutes(480);
        report.setCreatedBy("confirm-operator");
        report.setResponsibleLeader("Confirmation Leader");
        reportId = reports.saveAndFlush(report).getId();
        entityManager.clear();
    }

    @Test
    void leaderConfirmationPersistsAndOperatorSeesLockedReport() throws Exception {
        mvc.perform(post("/api/v1/production-reports/{id}/confirm", reportId)
                .with(user("confirm-leader").authorities(() -> "ROLE_LEADER")))
                .andExpect(status().isOk());
        entityManager.flush();
        entityManager.clear();
        var saved = reports.findForUpdate(reportId).orElseThrow();
        assertEquals("confirm-leader", saved.getConfirmedBy());
        assertNotNull(saved.getConfirmedAt());

        mvc.perform(get("/api/v1/production-reports/mine")
                .with(user("confirm-operator").authorities(() -> "ROLE_OPERATOR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].confirmedBy").value("confirm-leader"))
                .andExpect(jsonPath("$[0].confirmedAt").isNotEmpty());
        mvc.perform(delete("/api/v1/production-reports")
                .with(user("confirm-operator").authorities(() -> "ROLE_OPERATOR"))
                .contentType(MediaType.APPLICATION_JSON).content("[" + reportId + "]"))
                .andExpect(status().isForbidden());
        assertTrue(reports.existsById(reportId));
    }

    @ParameterizedTest
    @EnumSource(value = Role.class, names = "ROLE_LEADER", mode = EnumSource.Mode.EXCLUDE)
    void otherRolesCannotCallConfirmationEndpoint(Role role) throws Exception {
        mvc.perform(post("/api/v1/production-reports/{id}/confirm", reportId)
                .with(user("confirm-operator").authorities(() -> role.name())))
                .andExpect(status().isForbidden());
        assertNull(reports.findById(reportId).orElseThrow().getConfirmedAt());
    }

    @Test
    void unrelatedLeaderCannotConfirmAndAnonymousRequestIsRejected() throws Exception {
        users.saveAndFlush(new User("other-leader", "encoded", "Other Leader", Role.ROLE_LEADER, "A1", true));
        mvc.perform(post("/api/v1/production-reports/{id}/confirm", reportId)
                .with(user("other-leader").authorities(() -> "ROLE_LEADER")))
                .andExpect(status().isForbidden())
                .andExpect(content().string("Bạn không phải cán bộ phụ trách của báo cáo này."));
        mvc.perform(post("/api/v1/production-reports/{id}/confirm", reportId))
                .andExpect(status().isUnauthorized());
        assertNull(reports.findById(reportId).orElseThrow().getConfirmedAt());
    }

    @Test
    void exportedConfirmationCanBeImportedByResponsibleLeaderWithDateAndLockIntact() throws Exception {
        var request = mapper.readValue("""
                {"lineCode":"CONFIRM-LINE","shiftName":"CONFIRM-SHIFT","machineCode":"CONFIRM-MACHINE",
                 "partNumber":"CONFIRM-PART","partName":"Confirmation Part","cycleTimeSeconds":60,
                 "totalOperatingMinutes":480,"downtimeMinutes":0,"inputQuantity":100,"goodQuantity":100,
                 "defectQuantity":0,"responsibleLeader":"Confirmation Leader"}
                """, com.swico.swico.dto.ProductionCalculationRequest.class);
        var original = reportService.createReport(request, "confirm-operator");
        reportService.confirmReport(original.id(), "confirm-leader");
        var confirmed = reportService.getMyReports("confirm-operator", null, null, null, "CONFIRM-PART").getFirst();
        byte[] excel = exportService.exportV9(java.util.List.of(confirmed));
        var file = new org.springframework.mock.web.MockMultipartFile("file", "confirmed.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", excel);
        var response = mvc.perform(multipart("/api/v1/production-reports/import").file(file)
                .with(user("confirm-leader").authorities(() -> "ROLE_LEADER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].confirmedBy").value("confirm-leader"))
                .andExpect(jsonPath("$[0].createdBy").value("confirm-operator"))
                .andReturn();
        var imported = mapper.readTree(response.getResponse().getContentAsString()).get(0);
        assertEquals(confirmed.confirmedAt().withNano(0), java.time.LocalDateTime.parse(imported.get("confirmedAt").asText()).withNano(0));
        assertNotEquals(original.id(), imported.get("id").asLong());
        assertNotNull(reports.findForUpdate(imported.get("id").asLong()).orElseThrow().getConfirmedAt());
    }
}
