package com.swico.swico.service;

import com.swico.swico.repository.DailyProductionReportRepository;
import com.swico.swico.repository.LineRepository;
import com.swico.swico.repository.ProductRepository;
import com.swico.swico.repository.ProductProcessRepository;
import com.swico.swico.repository.ShiftRepository;
import com.swico.swico.repository.UserRepository;
import com.swico.swico.entity.Role;
import com.swico.swico.entity.User;
import com.swico.swico.entity.Line;
import com.swico.swico.entity.DailyProductionReport;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.DataFormat;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Calendar;
import java.util.GregorianCalendar;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProductionReportServiceTest {

    @Test
    void importedOverridesShouldNotRestoreAvailabilityForNonElectricMachine() throws Exception {
        var request = new com.fasterxml.jackson.databind.ObjectMapper().convertValue(Map.of(
                "machineCode", "MP-03", "cycleTimeSeconds", 60, "totalOperatingMinutes", 100,
                "downtimeMinutes", 20, "inputQuantity", 100, "goodQuantity", 90,
                "availabilityRate", 0.5, "performanceRate", 0.8, "qualityRate", 0.9, "oee", 0.36
        ), com.swico.swico.dto.ProductionCalculationRequest.class);
        var machineRepository = org.mockito.Mockito.mock(com.swico.swico.repository.MachineRepository.class);
        var calculator = new ProductionFormulaService(machineRepository);
        var calculated = calculator.calculate(request, 100);
        when(formulaService.isNonElectricMachine("MP-03")).thenReturn(true);
        when(formulaService.nonElectricOee(new java.math.BigDecimal("0.8"), new java.math.BigDecimal("0.9"))).thenCallRealMethod();
        when(formulaService.evaluationLabel(new java.math.BigDecimal("0.7200"))).thenCallRealMethod();
        Method method = ProductionReportService.class.getDeclaredMethod("mergeCalculated",
                com.swico.swico.dto.ProductionCalculationResponse.class, com.swico.swico.dto.ProductionCalculationRequest.class);
        method.setAccessible(true);
        var result = (com.swico.swico.dto.ProductionCalculationResponse) method.invoke(service, calculated, request);
        org.junit.jupiter.api.Assertions.assertNull(result.availabilityRate());
        assertEquals(new java.math.BigDecimal("0.7200"), result.oee());
    }

    @Mock
    private DailyProductionReportRepository reportRepository;

    @Mock
    private LineRepository lineRepository;

    @Mock
    private ProductRepository productRepository;

    @Mock
    private ProductProcessRepository productProcessRepository;

    @Mock
    private ShiftRepository shiftRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private MasterDataService masterDataService;

    @Mock
    private ProductionFormulaService formulaService;

    @InjectMocks
    private ProductionReportService service;

    @Test
    void dashboardShouldIncludeAllLinesAndSetIdleLinesToZero() {
        LocalDate day = LocalDate.of(2026, 11, 3);
        Line a1 = dashboardLine("A1");
        Line a2 = dashboardLine("A2");
        Line a3 = dashboardLine("A3");
        when(lineRepository.findAll()).thenReturn(List.of(a3, a1, a2));
        when(reportRepository.findByReportDateBetweenOrderByReportDateDescCreatedAtDesc(day, day))
                .thenReturn(List.of(dashboardReport(a1, 100, "0.8"), dashboardReport(a3, 0, "0.9")));

        var result = service.getDashboard(day, null, null, null);

        assertEquals(List.of("A1", "A2", "A3"), result.lines().stream().map(line -> line.lineCode()).toList());
        assertEquals(new BigDecimal("0.8000"), result.lines().get(0).oee());
        for (var idle : result.lines().subList(1, 3)) {
            assertEquals(BigDecimal.ZERO, idle.oee());
            assertFalse(idle.hasProduction());
        }
        assertEquals(1L, result.activeLines());
        assertEquals(0L, result.warningCount());
        assertEquals(new BigDecimal("0.2667"), result.averageOee());
    }

    @Test
    void dashboardWithNoReportsShouldStillReturnAllLinesAtZero() {
        LocalDate day = LocalDate.of(2026, 11, 3);
        when(lineRepository.findAll()).thenReturn(List.of(dashboardLine("A1"), dashboardLine("A2")));
        when(reportRepository.findByReportDateBetweenOrderByReportDateDescCreatedAtDesc(day, day)).thenReturn(List.of());

        var result = service.getDashboard(day, null, null, null);

        assertEquals(2, result.lines().size());
        assertEquals(0L, result.activeLines());
        assertEquals(0L, result.warningCount());
        assertEquals(new BigDecimal("0.0000"), result.averageOee());
        assertEquals(BigDecimal.ZERO, result.lines().get(0).oee());
    }

    @Test
    void dashboardLineFilterShouldIncludeSelectedIdleLineOnly() {
        LocalDate day = LocalDate.of(2026, 11, 3);
        Line a1 = dashboardLine("A1");
        when(lineRepository.findAll()).thenReturn(List.of(a1, dashboardLine("A2")));
        when(reportRepository.findByReportDateBetweenOrderByReportDateDescCreatedAtDesc(day, day))
                .thenReturn(List.of(dashboardReport(a1, 100, "0.8")));

        var result = service.getDashboard(day, null, null, "A2");

        assertEquals(1, result.lines().size());
        assertEquals("A2", result.lines().get(0).lineCode());
        assertEquals(BigDecimal.ZERO, result.lines().get(0).oee());
        assertEquals(0L, result.activeLines());
    }

    @Test
    void dashboardShouldAveragePerLineOverSelectedRange() {
        LocalDate from = LocalDate.of(2026, 11, 1);
        LocalDate to = LocalDate.of(2026, 11, 3);
        Line a1 = dashboardLine("A1");
        Line a2 = dashboardLine("A2");
        when(lineRepository.findAll()).thenReturn(List.of(a1, a2));
        when(reportRepository.findByReportDateBetweenOrderByReportDateDescCreatedAtDesc(from, to))
                .thenReturn(List.of(dashboardReport(a1, 100, "0.5"), dashboardReport(a1, 100, "0.9"), dashboardReport(a2, 100, "0.9")));

        var result = service.getDashboard(null, from, to, null);

        assertEquals("2026-11-01 - 2026-11-03", result.reportDate());
        assertEquals(new BigDecimal("0.7000"), result.lines().get(0).oee());
        assertEquals(new BigDecimal("0.8000"), result.averageOee());
        assertEquals(2L, result.activeLines());
    }

    @Test
    void dashboardShouldPreserveNonElectricOeeAndExcludeItsAvailability() {
        LocalDate day = LocalDate.of(2026, 11, 3);
        Line a1 = dashboardLine("A1");
        DailyProductionReport report = dashboardReport(a1, 100, "0.5");
        report.setMachineCode("MP-03");
        report.setPerformanceRate(new BigDecimal("0.9"));
        report.setQualityRate(new BigDecimal("0.95"));
        when(lineRepository.findAll()).thenReturn(List.of(a1, dashboardLine("A2")));
        when(reportRepository.findByReportDateBetweenOrderByReportDateDescCreatedAtDesc(day, day)).thenReturn(List.of(report));
        when(formulaService.isNonElectricMachine("MP-03")).thenReturn(true);
        when(formulaService.nonElectricOee(new BigDecimal("0.9"), new BigDecimal("0.95"))).thenCallRealMethod();

        var result = service.getDashboard(day, null, null, null);

        assertNull(result.lines().get(0).availabilityRate());
        assertEquals(new BigDecimal("0.8550"), result.lines().get(0).oee());
        assertEquals(BigDecimal.ZERO, result.lines().get(1).oee());
        assertEquals(new BigDecimal("0.4275"), result.averageOee());
    }

    @Test
    void dashboardShouldSeparateMachineTypesWithinSameLine() {
        LocalDate day = LocalDate.of(2026, 11, 3);
        Line a1 = dashboardLine("A1");
        DailyProductionReport electric = dashboardReport(a1, 100, "0.4");
        electric.setMachineCode("TC-01");
        DailyProductionReport manual = dashboardReport(a1, 100, "0.1");
        manual.setMachineCode("MP-03");
        manual.setPerformanceRate(new BigDecimal("0.9"));
        manual.setQualityRate(new BigDecimal("0.95"));
        when(lineRepository.findAll()).thenReturn(List.of(a1, dashboardLine("A2")));
        when(reportRepository.findByReportDateBetweenOrderByReportDateDescCreatedAtDesc(day, day))
                .thenReturn(List.of(electric, manual));
        when(formulaService.isNonElectricMachine("TC-01")).thenReturn(false);
        when(formulaService.isNonElectricMachine("MP-03")).thenReturn(true);
        when(formulaService.nonElectricOee(new BigDecimal("0.9"), new BigDecimal("0.95"))).thenCallRealMethod();

        var result = service.getDashboard(day, null, null, null);

        assertEquals(new BigDecimal("0.4000"), result.electric().lines().get(0).oee());
        assertEquals(new BigDecimal("0.2000"), result.electric().averageOee());
        assertEquals(new BigDecimal("1.0000"), result.electric().averageAvailability());
        assertEquals(1L, result.electric().warningCount());
        assertEquals(new BigDecimal("0.8550"), result.nonElectric().lines().get(0).oee());
        assertEquals(new BigDecimal("0.4275"), result.nonElectric().averageOee());
        assertEquals(new BigDecimal("0.9000"), result.nonElectric().averagePerformance());
        assertEquals(new BigDecimal("0.9500"), result.nonElectric().averageQuality());
        assertNull(result.nonElectric().averageAvailability());
        assertEquals(0L, result.nonElectric().warningCount());
        for (var group : List.of(result.electric(), result.nonElectric())) {
            assertEquals(2, group.lines().size());
            assertEquals(1L, group.activeLines());
            assertFalse(group.lines().get(1).hasProduction());
            assertEquals(BigDecimal.ZERO, group.lines().get(1).oee());
        }
        assertNull(result.nonElectric().lines().get(1).availabilityRate());
    }

    @Test
    void dashboardShouldKeepOtherPowerGroupIdleWhenFilteringLineAndDates() {
        LocalDate from = LocalDate.of(2026, 11, 1);
        LocalDate to = LocalDate.of(2026, 11, 3);
        Line a1 = dashboardLine("A1");
        Line a2 = dashboardLine("A2");
        when(lineRepository.findAll()).thenReturn(List.of(a1, a2));
        when(reportRepository.findByReportDateBetweenOrderByReportDateDescCreatedAtDesc(from, to))
                .thenReturn(List.of(dashboardReport(a1, 100, "0.9"), dashboardReport(a2, 100, "0.8")));

        var result = service.getDashboard(null, from, to, "A2");

        assertEquals("2026-11-01 - 2026-11-03", result.reportDate());
        assertEquals(1, result.electric().lines().size());
        assertEquals("A2", result.electric().lines().get(0).lineCode());
        assertEquals(new BigDecimal("0.8000"), result.electric().averageOee());
        assertEquals(0L, result.nonElectric().activeLines());
        assertEquals(new BigDecimal("0.0000"), result.nonElectric().averageOee());
        assertFalse(result.nonElectric().lines().get(0).hasProduction());
        assertNull(result.nonElectric().lines().get(0).availabilityRate());
    }

    private Line dashboardLine(String code) {
        Line line = new Line();
        line.setLineCode(code);
        return line;
    }

    private DailyProductionReport dashboardReport(Line line, int input, String oee) {
        DailyProductionReport report = new DailyProductionReport();
        report.setLine(line);
        report.setInputQuantity(input);
        report.setOee(new BigDecimal(oee));
        report.setAvailabilityRate(BigDecimal.ONE);
        report.setPerformanceRate(BigDecimal.ONE);
        report.setQualityRate(BigDecimal.ONE);
        return report;
    }

    @Test
    void parseLocalDateShouldHandleExcelDateCells() throws Exception {
        Workbook workbook = WorkbookFactory.create(true);
        Sheet sheet = workbook.createSheet("test");
        Row row = sheet.createRow(0);
        Cell cell = row.createCell(0);

        CellStyle style = workbook.createCellStyle();
        DataFormat format = workbook.createDataFormat();
        style.setDataFormat(format.getFormat("yyyy/mm/dd"));
        cell.setCellStyle(style);
        cell.setCellValue(new GregorianCalendar(2024, Calendar.FEBRUARY, 20).getTime());

        Method method = ProductionReportService.class.getDeclaredMethod("parseLocalDate", Cell.class);
        method.setAccessible(true);

        Object result = method.invoke(service, cell);

        assertNotNull(result);
        assertEquals(LocalDate.of(2024, 2, 20), result);
    }

    @Test
    @SuppressWarnings("unchecked")
    void buildHeaderIndexShouldMatchCurrentExportLayout() throws Exception {
        Workbook workbook = WorkbookFactory.create(true);
        Sheet sheet = workbook.createSheet("test");
        Row row = sheet.createRow(0);
        String[] headers = {
                "\u8f38\u5165\u6642\u9593\nGiờ nhập", "\u65e5\u671f\nNgày", "\u7dda\u5225\nChuyền", "\u73ed\u5225\nCa (Dropdown)", "\u6a5f\u53f0\nMã Máy", "\u5ba2\u6236\nKhách hàng",
                "\u4f5c\u54e1\nNhân Viên Thao Tác", "\u5de5\u4f5c\u72c0\u614b\nTrạng thái làm việc", "\u8ca0\u8cac\u5e79\u90e8\nCán Bộ Phụ Trách", "\u6599\u865f\nMã Hàng",
                "\u54c1\u540d\nTên Hàng", "\u5de5\u5e8f\nCông Đoạn", "C/T (\u79d2)", "\u7e3d\u52d5\u6642\u9593(\u5206)\nTổng TG", "\u505c\u6a5f(\u5206)\nTG Dừng",
                "\u505c\u6a5f\u539f\u56e0\nLý Do Dừng", "\u505c\u6a5f\u6642\u9593\nThời Gian", "\u6a19\u6e96\u5de5\u6642(\u5206)\nTG Ca", "\u6bcf\u65e5\u76ee\u6a19\nMục tiêu ngày", "\u5be6\u969b\u76ee\u6a19\nMục Tiêu", "\u6295\u5165\u6578\nSL Nhập",
                "\u826f\u54c1\u6578\nSL Đạt", "\u4e0d\u826f\u6578\nSL Lỗi", "\u4e0d\u826f\u6578\nSL Lỗi\n(\u5167\u88fd)", "\u4e0d\u826f\u6578\nSL Lỗi\n(\u5916\u88fd)", "Lotno",
                "\u8cac\u4efb\nTrách Nhiệm", "\u6263\u9ede\u6578\n% Trừ", "\u751f\u7522\u6548\u7387\nHiệu Suất", "\u6bcf\u65e5\u76ee\u6a19\u6548\u7387\nHiệu suất mục tiêu ngày", "\u7a3c\u52d5\u7387 A", "\u6027\u80fd\u7387 P", "\u826f\u54c1\u7387 Q", "OEE", "\u8a55\u50f9\nĐánh Giá", "\u7c3d\u540d"
        };
        for (int i = 0; i < headers.length; i++) {
            row.createCell(i).setCellValue(headers[i]);
        }
        row.createCell(35).setCellValue("\u7c3d\u540d");

        Method method = ProductionReportService.class.getDeclaredMethod("buildHeaderIndex", Row.class);
        method.setAccessible(true);

        Map<String, Integer> result = (Map<String, Integer>) method.invoke(service, row);

        assertEquals(0, result.get("createdAt"));
        assertEquals(5, result.get("company"));
        assertEquals(18, result.get("dailyTargetDayQuantity"));
        assertEquals(19, result.get("dailyTargetQuantity"));
        assertEquals(20, result.get("inputQuantity"));
        assertEquals(21, result.get("goodQuantity"));
        assertEquals(22, result.get("defectQuantity"));
        assertEquals(23, result.get("internalDefectQuantity"));
        assertEquals(24, result.get("externalDefectQuantity"));
        assertEquals(25, result.get("lotNo"));
        assertEquals(26, result.get("responsibility"));
        assertEquals(27, result.get("deductionPercent"));
        assertEquals(28, result.get("productionEfficiency"));
        assertEquals(29, result.get("dailyTargetEfficiency"));
        assertEquals(30, result.get("availabilityRate"));
        assertEquals(31, result.get("performanceRate"));
        assertEquals(32, result.get("qualityRate"));
        assertEquals(33, result.get("oee"));
        assertEquals(34, result.get("evaluationLabel"));
        assertEquals(7, result.get("employmentStatus"));

        row.createCell(36).setCellValue("Trạng thái xác nhận");
        row.createCell(37).setCellValue("Người xác nhận");
        row.createCell(38).setCellValue("Thời điểm xác nhận");
        Map<String, Integer> confirmationHeaders = (Map<String, Integer>) method.invoke(service, row);
        assertEquals(36, confirmationHeaders.get("confirmationStatus"));
        assertEquals(37, confirmationHeaders.get("confirmedBy"));
        assertEquals(38, confirmationHeaders.get("confirmedAt"));
        assertEquals(1, confirmationHeaders.get("reportDate"));

        Row legacyRow = sheet.createRow(1);
        for (int i = 0; i < headers.length; i++) {
            if (i != 7) {
                legacyRow.createCell(i > 7 ? i - 1 : i).setCellValue(headers[i]);
            }
        }
        legacyRow.createCell(34).setCellValue(headers[7]);
        legacyRow.createCell(35).setCellValue("\u7c3d\u540d");
        Map<String, Integer> legacyResult = (Map<String, Integer>) method.invoke(service, legacyRow);
        assertEquals(34, legacyResult.get("employmentStatus"));
        assertEquals(7, legacyResult.get("responsibleLeader"));
        assertEquals(19, legacyResult.get("inputQuantity"));
    }

    @Test
    void importedEmploymentStatusShouldRecognizeTraineeAndDefaultToNormal() throws Exception {
        Method method = ProductionReportService.class.getDeclaredMethod("normalizeEmploymentStatus", String.class);
        method.setAccessible(true);

        assertEquals("TRAINEE", method.invoke(service, "Học việc"));
        assertEquals("TRAINEE", method.invoke(service, "TRAINEE"));
        assertEquals("TRAINEE", method.invoke(service, "\u5b78\u5f92"));
        assertEquals("NORMAL", method.invoke(service, "Làm bình thường"));
        assertEquals("NORMAL", method.invoke(service, ""));
        assertEquals("NORMAL", method.invoke(service, new Object[]{null}));
    }

    @Test
    void resolveImportedCreatedByShouldMatchOperatorFullName() throws Exception {
        User operator = new User("260306", "encoded", "TẠO PHI LONG 曹飛龍", Role.ROLE_OPERATOR, "A1", true);
        when(userRepository.findByUsername("TẠO PHI LONG")).thenReturn(java.util.Optional.empty());
        when(userRepository.findByActiveTrueOrderByFullNameAscUsernameAsc()).thenReturn(List.of(operator));

        Method method = ProductionReportService.class.getDeclaredMethod("resolveImportedCreatedBy", String.class, String.class);
        method.setAccessible(true);

        Object result = method.invoke(service, "TẠO PHI LONG", "admin");

        assertEquals("260306", result);
    }

    @Test
    void resolveImportedCreatedByShouldKeepExcelNameWhenNoAccountMatches() throws Exception {
        when(userRepository.findByUsername("Người ngoài Excel")).thenReturn(java.util.Optional.empty());
        when(userRepository.findByActiveTrueOrderByFullNameAscUsernameAsc()).thenReturn(List.of());

        Method method = ProductionReportService.class.getDeclaredMethod("resolveImportedCreatedBy", String.class, String.class);
        method.setAccessible(true);

        Object result = method.invoke(service, "Người ngoài Excel", "admin");

        assertEquals("Người ngoài Excel", result);
    }
}
