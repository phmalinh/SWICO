package com.swico.swico.service;

import com.swico.swico.config.AppClock;
import com.swico.swico.entity.DailyProductionReport;
import com.swico.swico.entity.Role;
import com.swico.swico.entity.User;
import com.swico.swico.repository.DailyProductionReportRepository;
import com.swico.swico.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import java.lang.reflect.Method;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Map;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.apache.poi.ss.usermodel.Row;
import java.lang.reflect.InvocationTargetException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ProductionReportConfirmationTest {
    private java.time.LocalDateTime importConfirmation(Row row, String responsible, String importer) throws Exception {
        Method method = ProductionReportService.class.getDeclaredMethod("resolveImportedConfirmation", Row.class, Map.class, String.class, String.class);
        method.setAccessible(true);
        try {
            return (LocalDateTime) method.invoke(service, row,
                    Map.of("confirmationStatus", 0, "confirmedBy", 1, "confirmedAt", 2), responsible, importer);
        } catch (InvocationTargetException ex) {
            if (ex.getCause() instanceof RuntimeException runtime) throw runtime;
            throw ex;
        }
    }

    @Test
    void importShouldPreserveFullDateTimeOnlyForAssignedLeader() throws Exception {
        when(userRepository.findByUsername("leader01")).thenReturn(Optional.of(user(Role.ROLE_LEADER)));
        LocalDateTime time = AppClock.now().minusDays(1).withNano(0);
        try (var workbook = new XSSFWorkbook()) {
            Row row = workbook.createSheet().createRow(0);
            row.createCell(0).setCellValue("Đã xác nhận / 已確認");
            row.createCell(1).setCellValue("leader01");
            row.createCell(2).setCellValue(time);
            var style = workbook.createCellStyle();
            style.setDataFormat(workbook.createDataFormat().getFormat("dd/mm/yyyy hh:mm:ss"));
            row.getCell(2).setCellStyle(style);
            assertEquals(time, importConfirmation(row, "Leader One", "leader01"));
            row.getCell(2).setCellValue("03/10/2026 14:05:09");
            assertEquals(LocalDateTime.of(2026, 10, 3, 14, 5, 9), importConfirmation(row, "Leader One", "leader01"));
            assertThrows(AccessDeniedException.class, () -> importConfirmation(row, "Other Leader", "leader01"));
            row.getCell(1).setCellValue("other-leader");
            assertThrows(AccessDeniedException.class, () -> importConfirmation(row, "Leader One", "leader01"));
        }
    }

    @ParameterizedTest
    @EnumSource(value = Role.class, names = "ROLE_LEADER", mode = EnumSource.Mode.EXCLUDE)
    void otherRolesCannotImportConfirmedStatus(Role role) throws Exception {
        when(userRepository.findByUsername("leader01")).thenReturn(Optional.of(user(role)));
        try (var workbook = new XSSFWorkbook()) {
            Row row = workbook.createSheet().createRow(0);
            row.createCell(0).setCellValue("Đã xác nhận");
            assertThrows(AccessDeniedException.class, () -> importConfirmation(row, "Leader One", "leader01"));
        }
    }

    @Test
    void importShouldKeepOldFilesPendingAndRejectConflictingOrInvalidMetadata() throws Exception {
        try (var workbook = new XSSFWorkbook()) {
            Row row = workbook.createSheet().createRow(0);
            assertNull(importConfirmation(row, "Leader One", "operator01"));
            row.createCell(0).setCellValue("Chưa xác nhận / 未確認");
            assertNull(importConfirmation(row, "Leader One", "operator01"));
            row.createCell(1).setCellValue("leader01");
            assertThrows(IllegalArgumentException.class, () -> importConfirmation(row, "Leader One", "operator01"));
            row.getCell(0).setCellValue("unknown status");
            assertThrows(IllegalArgumentException.class, () -> importConfirmation(row, "Leader One", "operator01"));
        }
        verifyNoInteractions(userRepository);
    }

    @Test
    void importShouldRejectAnonymousConfirmationAndFutureDate() throws Exception {
        when(userRepository.findByUsername("leader01")).thenReturn(Optional.of(user(Role.ROLE_LEADER)));
        try (var workbook = new XSSFWorkbook()) {
            Row row = workbook.createSheet().createRow(0);
            row.createCell(0).setCellValue("已確認");
            assertThrows(AccessDeniedException.class, () -> importConfirmation(row, "Leader One", null));
            row.createCell(2).setCellValue(AppClock.now().plusDays(1).toString());
            assertThrows(IllegalArgumentException.class, () -> importConfirmation(row, "Leader One", "leader01"));
            row.getCell(2).setCellValue("not-a-date");
            assertThrows(IllegalArgumentException.class, () -> importConfirmation(row, "Leader One", "leader01"));
        }
    }
    @Mock private DailyProductionReportRepository reportRepository;
    @Mock private UserRepository userRepository;
    @InjectMocks private ProductionReportService service;

    private User user(Role role) {
        return new User("leader01", "encoded", "Leader One", role, "A1", true);
    }

    private DailyProductionReport report() {
        DailyProductionReport report = new DailyProductionReport();
        report.setId(1L);
        report.setCreatedBy("operator01");
        report.setResponsibleLeader("Leader One");
        report.setCreatedAt(AppClock.now());
        return report;
    }

    @Test
    void assignedLeaderCanConfirmOnceAndMetadataCannotBeOverwritten() {
        User leader = user(Role.ROLE_LEADER);
        DailyProductionReport report = report();
        when(userRepository.findByUsername("leader01")).thenReturn(Optional.of(leader));
        when(reportRepository.findForUpdate(1L)).thenReturn(Optional.of(report));

        service.confirmReport(1L, "leader01");
        assertEquals("leader01", report.getConfirmedBy());
        assertNotNull(report.getConfirmedAt());
        LocalDateTime confirmedAt = report.getConfirmedAt();
        service.confirmReport(1L, "leader01");
        assertEquals(confirmedAt, report.getConfirmedAt());
        verify(reportRepository, times(1)).save(report);
    }

    @Test
    void assignedUsernameCanConfirmEvenForOlderReport() {
        DailyProductionReport report = report();
        report.setResponsibleLeader("leader01");
        report.setCreatedAt(AppClock.now().minusDays(10));
        when(userRepository.findByUsername("leader01")).thenReturn(Optional.of(user(Role.ROLE_LEADER)));
        when(reportRepository.findForUpdate(1L)).thenReturn(Optional.of(report));
        service.confirmReport(1L, "leader01");
        assertNotNull(report.getConfirmedAt());
    }

    @ParameterizedTest
    @EnumSource(value = Role.class, names = "ROLE_LEADER", mode = EnumSource.Mode.EXCLUDE)
    void otherRolesCannotConfirmEvenWhenAssigned(Role role) {
        when(userRepository.findByUsername("leader01")).thenReturn(Optional.of(user(role)));
        assertThrows(AccessDeniedException.class, () -> service.confirmReport(1L, "leader01"));
        verifyNoInteractions(reportRepository);
    }

    @Test
    void unrelatedLeaderOrPartialNameCannotConfirm() {
        DailyProductionReport report = report();
        report.setResponsibleLeader("Leader One Other");
        when(userRepository.findByUsername("leader01")).thenReturn(Optional.of(user(Role.ROLE_LEADER)));
        when(reportRepository.findForUpdate(1L)).thenReturn(Optional.of(report));
        assertThrows(AccessDeniedException.class, () -> service.confirmReport(1L, "leader01"));
        assertNull(report.getConfirmedAt());
        verify(reportRepository, never()).save(any());
    }

    @Test
    void inactiveOrMissingUserCannotConfirm() {
        User leader = user(Role.ROLE_LEADER);
        leader.setActive(false);
        when(userRepository.findByUsername("leader01")).thenReturn(Optional.of(leader));
        assertThrows(AccessDeniedException.class, () -> service.confirmReport(1L, "leader01"));
        assertThrows(AccessDeniedException.class, () -> service.confirmReport(1L, null));
        verifyNoInteractions(reportRepository);
    }

    @ParameterizedTest
    @EnumSource(value = Role.class, names = "ROLE_ADMIN", mode = EnumSource.Mode.EXCLUDE)
    void confirmedReportBlocksUpdateAndDeleteForNonAdmins(Role role) {
        DailyProductionReport report = report();
        report.setCreatedBy("leader01");
        report.setConfirmedAt(AppClock.now());
        when(userRepository.findByUsername("leader01")).thenReturn(Optional.of(user(role)));
        when(reportRepository.findForUpdate(1L)).thenReturn(Optional.of(report));
        when(reportRepository.findAllForUpdate(List.of(1L))).thenReturn(List.of(report));

        assertThrows(AccessDeniedException.class, () -> service.updateReport(1L, null, "leader01"));
        assertThrows(AccessDeniedException.class, () -> service.deleteReportsByIds(List.of(1L), "leader01"));
        verify(reportRepository, never()).save(any());
        verify(reportRepository, never()).deleteAllById(any());
    }

    @Test
    void confirmedReportRemainsVisibleAndAdminKeepsExistingEditPermission() throws Exception {
        DailyProductionReport report = report();
        report.setConfirmedAt(AppClock.now());
        Method canModify = ProductionReportService.class.getDeclaredMethod("canModifyReport", DailyProductionReport.class, User.class, String.class);
        canModify.setAccessible(true);
        assertEquals(true, canModify.invoke(service, report, user(Role.ROLE_ADMIN), "leader01"));
        Method canView = ProductionReportService.class.getDeclaredMethod("canAppearInMyReports", DailyProductionReport.class, User.class, String.class);
        canView.setAccessible(true);
        assertEquals(true, canView.invoke(service, report, user(Role.ROLE_LEADER), "leader01"));
        assertEquals(true, canView.invoke(service, report,
                new User("operator01", "encoded", "Operator", Role.ROLE_OPERATOR, "A1", true), "operator01"));
    }
}
