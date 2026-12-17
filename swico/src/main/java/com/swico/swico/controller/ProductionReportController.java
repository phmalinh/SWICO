package com.swico.swico.controller;

import com.swico.swico.config.AppClock;
import com.swico.swico.dto.DashboardSummaryResponse;
import com.swico.swico.dto.ProductionCalculationRequest;
import com.swico.swico.dto.ProductionCalculationResponse;
import com.swico.swico.dto.ProductionReportResponse;
import com.swico.swico.dto.PivotExportRequest;
import com.swico.swico.dto.PivotDetailExportRequest;
import com.swico.swico.service.AuditLogService;
import com.swico.swico.service.ProductionExportService;
import com.swico.swico.service.ProductionReportService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

//import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/v1/production-reports")
@CrossOrigin(origins = "*")
public class ProductionReportController {

    private static final Logger logger = LoggerFactory.getLogger(ProductionReportController.class);

    private final ProductionReportService reportService;
    private final ProductionExportService exportService;
    private final AuditLogService auditLogService;

    public ProductionReportController(ProductionReportService reportService,
                                      ProductionExportService exportService,
                                      AuditLogService auditLogService) {
        this.reportService = reportService;
        this.exportService = exportService;
        this.auditLogService = auditLogService;
    }

    @PostMapping("/calculate")
    public ProductionCalculationResponse calculate(@Valid @RequestBody ProductionCalculationRequest request) {
        return reportService.calculate(request);
    }

    @PostMapping
    public ProductionReportResponse create(@Valid @RequestBody ProductionCalculationRequest request, Authentication authentication) {
        String username = authentication != null ? authentication.getName() : "SYSTEM";
        ProductionReportResponse response = reportService.createReport(request, username);
        auditLogService.record(
                "CREATE",
                "DailyProductionReport",
                response.id(),
                username,
                String.format("Tạo báo cáo ca %s - %s", response.lineCode(), response.partNumber())
        );
        return response;
    }

    @PutMapping("/{id}")
    public ProductionReportResponse update(@PathVariable Long id, @Valid @RequestBody ProductionCalculationRequest request, Authentication authentication) {
        String username = authentication != null ? authentication.getName() : "SYSTEM";
        ProductionReportResponse response = reportService.updateReport(id, request, username);
        auditLogService.record(
                "UPDATE",
                "DailyProductionReport",
                response.id(),
                username,
                String.format("Cập nhật báo cáo %s - %s", response.lineCode(), response.partNumber())
        );
        return response;
    }

    @PostMapping("/{id}/confirm")
    @org.springframework.security.access.prepost.PreAuthorize("hasAuthority('ROLE_LEADER')")
    public void confirm(@PathVariable Long id, Authentication authentication) {
        String username = authentication.getName();
        reportService.confirmReport(id, username);
        auditLogService.record("CONFIRM", "DailyProductionReport", id, username, "Xác nhận báo cáo OEE #" + id);
    }

    @GetMapping("/today")
    public List<ProductionReportResponse> today(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate reportDate,
            @RequestParam(required = false) String lineCode,
            @RequestParam(required = false) String machineCode,
            @RequestParam(required = false) String partNumber,
            @RequestParam(required = false) String operatorName
    ) {
        return reportService.getTodayReports(reportDate, lineCode, machineCode, partNumber, operatorName);
    }

    @GetMapping
    public List<ProductionReportResponse> search(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String lineCode,
            @RequestParam(required = false) String shiftName,
            @RequestParam(required = false) String partNumber,
            @RequestParam(required = false) String operatorName
    ) {
        return reportService.getReports(from, to, lineCode, shiftName, partNumber, operatorName);
    }

    @GetMapping("/dashboard")
    public DashboardSummaryResponse dashboard(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate reportDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String lineCode
    ) {
        return reportService.getDashboard(reportDate, from, to, lineCode);
    }

    @GetMapping("/mine")
    public List<ProductionReportResponse> mine(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate reportDate,
            @RequestParam(required = false) String lineCode,
            @RequestParam(required = false) String shiftName,
            @RequestParam(required = false) String partNumber,
            Authentication authentication
    ) {
        String username = authentication != null ? authentication.getName() : null;
        if (username == null) {
            return java.util.Collections.emptyList();
        }
        return reportService.getMyReports(username, reportDate, lineCode, shiftName, partNumber);
    }

    @PostMapping("/export-pivot-detail")
    public ResponseEntity<byte[]> exportPivotDetail(@Valid @RequestBody PivotDetailExportRequest request) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"Pivot_ChiTiet.xlsx\"")
                .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(exportService.exportPivotDetail(request));
    }

    @PostMapping("/export-pivot")
    public ResponseEntity<byte[]> exportPivot(@Valid @RequestBody PivotExportRequest request) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"Pivot.xlsx\"")
                .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(exportService.exportPivot(request));
    }

    @GetMapping("/export-v9")
    public ResponseEntity<byte[]> exportV9(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String lineCode,
            @RequestParam(required = false) String shiftName,
            @RequestParam(required = false) String partNumber,
            @RequestParam(required = false) String operatorName
    ) {
        List<ProductionReportResponse> reports = reportService.getReports(from, to, lineCode, shiftName, partNumber, operatorName);
        byte[] bytes = exportService.exportV9(reports);
        String filename = "OEE_V9_" + (from != null ? from : AppClock.today()) + "_" + (to != null ? to : AppClock.today()) + ".xlsx";
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(bytes);
    }

    // @PostMapping(value = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    // public List<ProductionReportResponse> importReports(@RequestPart("file") MultipartFile file, Authentication authentication) {
    //     List<ProductionReportResponse> reports = reportService.importReports(file);
    //     if (reports != null) {
    //         reports.forEach(report -> auditLogService.record(
    //                 "CREATE",
    //                 "DailyProductionReport",
    //                 report.id(),
    //                 authentication.getName(),
    //                 String.format("Nhập báo cáo từ Excel %s - %s", report.lineCode(), report.partNumber())
    //         ));
    //     }
    //     return reports;
    // }
    @PostMapping(value = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public List<ProductionReportResponse> importReports(
            @RequestParam("file") MultipartFile file, //  Đổi từ @RequestPart sang @RequestParam
            Authentication authentication
    ) {
        logger.info("Import endpoint reached, fileName={}, authPresent={}, username={}", file != null ? file.getOriginalFilename() : null, authentication != null, authentication != null ? authentication.getName() : null);
        String username = (authentication != null) ? authentication.getName() : "SYSTEM";
        List<ProductionReportResponse> reports = reportService.importReports(file, username);

        if (reports != null) {
            reports.forEach(report -> auditLogService.record(
                    "CREATE",
                    "DailyProductionReport",
                    report.id(),
                    username,
                    String.format("Nhập báo cáo từ Excel %s - %s", report.lineCode(), report.partNumber())
            ));
        }
        return reports;
    }

    @DeleteMapping
    public void deleteReports(@RequestBody java.util.List<Long> ids, Authentication authentication) {
        String username = authentication != null ? authentication.getName() : "SYSTEM";
        reportService.deleteReportsByIds(ids, username);
        if (ids != null) {
            ids.forEach(id -> auditLogService.record(
                    "DELETE",
                    "DailyProductionReport",
                    id,
                    username,
                    String.format("Xóa báo cáo OEE #%d", id)
            ));
        }
    }
}
