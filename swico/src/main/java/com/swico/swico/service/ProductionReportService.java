package com.swico.swico.service;

import com.swico.swico.config.AppClock;
import com.swico.swico.dto.*;
import com.swico.swico.entity.DailyProductionReportDowntime;
import com.swico.swico.entity.DailyProductionReport;
import com.swico.swico.entity.DailyProductionReportLot;
import com.swico.swico.entity.Line;
import com.swico.swico.entity.Product;
import com.swico.swico.entity.ProductProcess;
import com.swico.swico.entity.Role;
import com.swico.swico.entity.Shift;
import com.swico.swico.entity.User;
import com.swico.swico.repository.DailyProductionReportLotRepository;
import com.swico.swico.repository.DailyProductionReportDowntimeRepository;
import com.swico.swico.repository.DailyProductionReportRepository;
import com.swico.swico.repository.LineRepository;
import com.swico.swico.repository.ProductRepository;
import com.swico.swico.repository.ProductProcessRepository;
import com.swico.swico.repository.ShiftRepository;
import com.swico.swico.repository.UserRepository;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.ss.util.CellRangeAddress;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
public class ProductionReportService {

    private static final Logger LOG = LoggerFactory.getLogger(ProductionReportService.class);

    private record ReportLookups(
            Map<Long, List<ProductionReportLotDto>> lots,
            Map<Long, List<ProductionReportDowntimeDto>> downtimes,
            Map<String, String> operatorNames,
            Map<Long, BigDecimal> cycleTimes,
            Map<String, Boolean> nonElectricMachines) {}

    private final DailyProductionReportRepository reportRepository;
    private final DailyProductionReportLotRepository reportLotRepository;
    private final DailyProductionReportDowntimeRepository reportDowntimeRepository;
    private final LineRepository lineRepository;
    private final ProductRepository productRepository;
    private final ProductProcessRepository productProcessRepository;
    private final ShiftRepository shiftRepository;
    private final UserRepository userRepository;
    private final MasterDataService masterDataService;
    private final ProductionFormulaService formulaService;

    public ProductionReportService(
            DailyProductionReportRepository reportRepository,
            DailyProductionReportLotRepository reportLotRepository,
            DailyProductionReportDowntimeRepository reportDowntimeRepository,
            LineRepository lineRepository,
            ProductRepository productRepository,
            ProductProcessRepository productProcessRepository,
            ShiftRepository shiftRepository,
            UserRepository userRepository,
            MasterDataService masterDataService,
            ProductionFormulaService formulaService
    ) {
        this.reportRepository = reportRepository;
        this.reportLotRepository = reportLotRepository;
        this.reportDowntimeRepository = reportDowntimeRepository;
        this.lineRepository = lineRepository;
        this.productRepository = productRepository;
        this.productProcessRepository = productProcessRepository;
        this.shiftRepository = shiftRepository;
        this.userRepository = userRepository;
        this.masterDataService = masterDataService;
        this.formulaService = formulaService;
    }

    @Transactional
    public ProductionReportResponse createReport(ProductionCalculationRequest request, String createdBy) {
        return createReport(request, createdBy, null);
    }

    private ProductionReportResponse createReport(ProductionCalculationRequest request, String createdBy, LocalDateTime importedCreatedAt) {
        return createReport(request, createdBy, importedCreatedAt, null, null);
    }

    private ProductionReportResponse createReport(ProductionCalculationRequest request, String createdBy,
            LocalDateTime importedCreatedAt, String confirmedBy, LocalDateTime confirmedAt) {
        ProductionCalculationRequest effectiveRequest = withEffectiveCycleTime(request);
        Shift shift = getOrCreateShift(effectiveRequest);
        final Integer effectiveShiftMinutes = shift.getStandardTimeMinutes();

        Line line = lineRepository.findByLineCode(effectiveRequest.lineCode())
                .orElseGet(() -> masterDataService.upsertLine(effectiveRequest.lineCode(), effectiveRequest.lineCode()));
        Product product = productRepository.findByPartNumber(effectiveRequest.partNumber())
                .orElseGet(() -> masterDataService.upsertProduct(effectiveRequest.partNumber(), effectiveRequest.partName(), null, effectiveRequest.cycleTimeSeconds()));

        DailyProductionReport entity = new DailyProductionReport();
        entity.setReportDate(effectiveRequest.reportDate() != null ? effectiveRequest.reportDate() : AppClock.today());
        entity.setLine(line);
        entity.setShift(shift);
        entity.setMachineCode(effectiveRequest.machineCode());
        entity.setProduct(product);
        entity.setProcessIds(joinProcessIds(effectiveRequest.processIds()));
        entity.setTotalOperatingMinutes(effectiveRequest.totalOperatingMinutes());
        entity.setDowntimeMinutes(effectiveRequest.downtimeMinutes());
        entity.setInputQuantity(effectiveRequest.inputQuantity());
        entity.setGoodQuantity(effectiveRequest.goodQuantity());
        entity.setDefectQuantity(effectiveRequest.defectQuantity());
        entity.setInternalDefectQuantity(effectiveRequest.internalDefectQuantity());
        entity.setExternalDefectQuantity(effectiveRequest.externalDefectQuantity());
        entity.setCompany(effectiveRequest.company());
        entity.setLotNo(effectiveRequest.lotNo());
        entity.setResponsibleLeader(effectiveRequest.responsibleLeader());
        entity.setEmploymentStatus(normalizeEmploymentStatus(effectiveRequest.employmentStatus()));
        entity.setCreatedBy(createdBy);
        entity.setCreatedAt(importedCreatedAt);
        entity.setConfirmedBy(confirmedBy);
        entity.setConfirmedAt(confirmedAt);
        entity.setDowntimeReason(effectiveRequest.downtimeReason());

        ProductionCalculationResponse calculated = formulaService.calculate(effectiveRequest, effectiveShiftMinutes);
        ProductionCalculationResponse effective = mergeCalculated(calculated, effectiveRequest);
        applyCalculatedFields(entity, effective);

        DailyProductionReport saved = reportRepository.save(entity);
        replaceReportLots(saved, effectiveRequest.lotRows());
        replaceReportDowntimes(saved, effectiveRequest.downtimeRows(), effectiveRequest.downtimeReason(), effectiveRequest.downtimeMinutes());
        return toResponse(saved, effective);
    }

    private void replaceReportLots(DailyProductionReport report, List<ProductionReportLotDto> lotRows) {
        if (report.getId() == null) return;
        reportLotRepository.deleteByReportId(report.getId());

        List<ProductionReportLotDto> effectiveRows = lotRows == null || lotRows.isEmpty()
                ? fallbackLotRows(report)
                : lotRows;

        effectiveRows.stream()
                .filter(this::hasLotData)
                .map(row -> toLotEntity(report, row))
                .forEach(reportLotRepository::save);
    }

    private List<ProductionReportLotDto> fallbackLotRows(DailyProductionReport report) {
        if (report.getLotNo() == null || report.getLotNo().isBlank()) {
            return java.util.Collections.emptyList();
        }
        return List.of(new ProductionReportLotDto(
                null,
                report.getLotNo(),
                report.getInputQuantity(),
                report.getGoodQuantity(),
                report.getDefectQuantity(),
                report.getInternalDefectQuantity(),
                report.getExternalDefectQuantity()
        ));
    }

    private boolean hasLotData(ProductionReportLotDto row) {
        return row != null && (
                (row.lotNo() != null && !row.lotNo().isBlank())
                        || number(row.inputQuantity()) > 0
                        || number(row.internalDefectQuantity()) > 0
                        || number(row.externalDefectQuantity()) > 0
        );
    }

    private DailyProductionReportLot toLotEntity(DailyProductionReport report, ProductionReportLotDto row) {
        int inputQuantity = number(row.inputQuantity());
        int internalDefectQuantity = number(row.internalDefectQuantity());
        int externalDefectQuantity = number(row.externalDefectQuantity());
        int defectQuantity = row.defectQuantity() != null
                ? number(row.defectQuantity())
                : internalDefectQuantity + externalDefectQuantity;
        int goodQuantity = row.goodQuantity() != null
                ? number(row.goodQuantity())
                : Math.max(inputQuantity - defectQuantity, 0);

        DailyProductionReportLot entity = new DailyProductionReportLot();
        entity.setReport(report);
        entity.setLotNo(row.lotNo());
        entity.setInputQuantity(inputQuantity);
        entity.setGoodQuantity(goodQuantity);
        entity.setDefectQuantity(defectQuantity);
        entity.setInternalDefectQuantity(internalDefectQuantity);
        entity.setExternalDefectQuantity(externalDefectQuantity);
        return entity;
    }

    private int number(Integer value) {
        return value != null ? Math.max(value, 0) : 0;
    }

    private void replaceReportDowntimes(DailyProductionReport report, List<ProductionReportDowntimeDto> downtimeRows, String downtimeReason, Integer downtimeMinutes) {
        if (report.getId() == null) return;
        reportDowntimeRepository.deleteByReportId(report.getId());

        List<ProductionReportDowntimeDto> effectiveRows = downtimeRows == null || downtimeRows.isEmpty()
                ? fallbackDowntimeRows(downtimeReason, downtimeMinutes)
                : downtimeRows;

        effectiveRows.stream()
                .filter(this::hasDowntimeData)
                .map(row -> toDowntimeEntity(report, row))
                .forEach(reportDowntimeRepository::save);
    }

    private List<ProductionReportDowntimeDto> fallbackDowntimeRows(String downtimeReason, Integer downtimeMinutes) {
        if (downtimeReason == null || downtimeReason.isBlank()) {
            return java.util.Collections.emptyList();
        }
        List<String> reasons = splitTextValues(downtimeReason);
        if (reasons.isEmpty()) {
            return java.util.Collections.emptyList();
        }
        return java.util.stream.IntStream.range(0, reasons.size())
                .mapToObj(index -> {
                    String reasonText = reasons.get(index);
                    Integer minutes = extractDowntimeMinutes(reasonText);
                    String reason = stripDowntimeMinutes(reasonText);
                    return new ProductionReportDowntimeDto(
                            null,
                            null,
                            reason,
                            minutes != null ? minutes : (index == 0 ? downtimeMinutes : 0),
                            null
                    );
                })
                .toList();
    }

    private boolean hasDowntimeData(ProductionReportDowntimeDto row) {
        return row != null && (
                (row.reason() != null && !row.reason().isBlank())
                        || number(row.minutes()) > 0
                        || (row.reasonCategoryCode() != null && !row.reasonCategoryCode().isBlank())
        );
    }

    private DailyProductionReportDowntime toDowntimeEntity(DailyProductionReport report, ProductionReportDowntimeDto row) {
        DailyProductionReportDowntime entity = new DailyProductionReportDowntime();
        entity.setReport(report);
        entity.setReasonCategoryCode(row.reasonCategoryCode());
        entity.setReason(row.reason());
        entity.setMinutes(number(row.minutes()));
        entity.setLotNo(row.lotNo());
        return entity;
    }

    private List<String> splitTextValues(String text) {
        if (text == null || text.isBlank()) {
            return java.util.Collections.emptyList();
        }
        return java.util.Arrays.stream(text.split("[\\r\\n]+|\\s*[;；]\\s*"))
                .map(String::trim)
                .filter(value -> !value.isEmpty())
                .toList();
    }

    private Integer extractDowntimeMinutes(String reasonText) {
        if (reasonText == null) return null;
        java.util.regex.Matcher matcher = java.util.regex.Pattern.compile("\\s+-\\s+(\\d+)\\s*$").matcher(reasonText);
        return matcher.find() ? parseIntegerText(matcher.group(1)) : null;
    }

    private String stripDowntimeMinutes(String reasonText) {
        if (reasonText == null) return null;
        return reasonText.replaceFirst("\\s+-\\s+\\d+\\s*$", "").trim();
    }

    private String joinProcessIds(java.util.List<Long> processIds) {
        if (processIds == null || processIds.isEmpty()) {
            return null;
        }
        return processIds.stream().map(String::valueOf).collect(java.util.stream.Collectors.joining(","));
    }

    private java.util.List<Long> parseProcessIds(String processIds) {
        if (processIds == null || processIds.isBlank()) {
            return java.util.Collections.emptyList();
        }
        return java.util.Arrays.stream(processIds.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .map(Long::valueOf)
                .toList();
    }

    @Transactional(readOnly = true)
    public ProductionCalculationResponse calculate(ProductionCalculationRequest request) {
        ProductionCalculationRequest effectiveRequest = withEffectiveCycleTime(request);
        Integer shiftMinutes = resolveShiftMinutes(effectiveRequest);
        return formulaService.calculate(effectiveRequest, shiftMinutes);
    }

    private Shift getOrCreateShift(ProductionCalculationRequest request) {
        String normalizedShiftName = normalizeShiftName(request.shiftName());
        return shiftRepository.findByShiftName(normalizedShiftName)
                .orElseGet(() -> masterDataService.upsertShift(normalizedShiftName, resolveShiftMinutes(request)));
    }

    private Integer resolveShiftMinutes(ProductionCalculationRequest request) {
        String normalizedShiftName = normalizeShiftName(request.shiftName());
        return shiftRepository.findByShiftName(normalizedShiftName)
                .map(Shift::getStandardTimeMinutes)
                .orElseGet(() -> {
                    if (request.shiftStandardTimeMinutes() != null) {
                        return request.shiftStandardTimeMinutes();
                    }
                    Integer formulaMinutes = formulaService.resolveShiftMinutes(normalizedShiftName);
                    return formulaMinutes != null ? formulaMinutes : request.totalOperatingMinutes();
                });
    }

    private String normalizeShiftName(String shiftName) {
        return shiftName != null ? shiftName.trim() : null;
    }

    private ProductionCalculationRequest withEffectiveCycleTime(ProductionCalculationRequest request) {
        BigDecimal cycleTimeSeconds = resolveProcessCycleTime(request.processIds());
        if (cycleTimeSeconds == null || cycleTimeSeconds.compareTo(BigDecimal.ZERO) <= 0) {
            cycleTimeSeconds = request.cycleTimeSeconds();
        }
        if (cycleTimeSeconds == null || cycleTimeSeconds.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Vui lòng chọn công đoạn có C/T hợp lệ.");
        }
        return new ProductionCalculationRequest(
                request.reportDate(),
                request.lineCode(),
                request.shiftName(),
                request.machineCode(),
                request.partNumber(),
                request.partName(),
                cycleTimeSeconds,
                request.processIds(),
                request.totalOperatingMinutes(),
                request.downtimeMinutes(),
                request.inputQuantity(),
                request.goodQuantity(),
                request.defectQuantity(),
                request.internalDefectQuantity(),
                request.externalDefectQuantity(),
                request.company(),
                request.lotNo(),
                request.responsibleLeader(),
                normalizeEmploymentStatus(request.employmentStatus()),
                request.downtimeReason(),
                request.responsibility(),
                request.deductionPercent(),
                request.shiftStandardTimeMinutes(),
                request.dailyTargetQuantity(),
                request.dailyTargetDayQuantity(),
                request.productionEfficiency(),
                request.dailyTargetEfficiency(),
                request.availabilityRate(),
                request.performanceRate(),
                request.qualityRate(),
                request.oee(),
                request.evaluationLabel(),
                request.lotRows(),
                request.downtimeRows()
        );
    }

    private BigDecimal resolveProcessCycleTime(java.util.List<Long> processIds) {
        if (processIds == null || processIds.isEmpty()) {
            return null;
        }
        List<ProductProcess> processes = productProcessRepository.findAllById(processIds);
        if (processes.isEmpty()) {
            return null;
        }
        Map<Long, BigDecimal> cycleTimeById = processes.stream()
                .filter(process -> process.getCycleTimeSeconds() != null && process.getCycleTimeSeconds().compareTo(BigDecimal.ZERO) > 0)
                .collect(java.util.stream.Collectors.toMap(
                        ProductProcess::getId,
                        ProductProcess::getCycleTimeSeconds,
                        (first, second) -> first
                ));
        return resolveProcessCycleTime(processIds, cycleTimeById);
    }

    private BigDecimal resolveProcessCycleTime(List<Long> processIds, Map<Long, BigDecimal> cycleTimeById) {
        if (processIds == null || processIds.isEmpty()) return null;
        BigDecimal total = processIds.stream()
                .map(cycleTimeById::get)
                .filter(value -> value != null && value.compareTo(BigDecimal.ZERO) > 0)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return total.compareTo(BigDecimal.ZERO) > 0 ? total : null;
    }

    private java.util.List<Long> resolveImportedProcessIds(String partNumber, String processText) {
        if (partNumber == null || partNumber.isBlank() || processText == null || processText.isBlank()) {
            return java.util.Collections.emptyList();
        }

        Product product = productRepository.findByPartNumber(partNumber).orElse(null);
        if (product == null || product.getId() == null) {
            return java.util.Collections.emptyList();
        }

        List<ProductProcess> productProcesses = productProcessRepository.findByProductIdOrderBySequence(product.getId());
        if (productProcesses.isEmpty()) {
            return java.util.Collections.emptyList();
        }

        Map<String, Long> processIdByName = new HashMap<>();
        for (ProductProcess process : productProcesses) {
            processIdByName.putIfAbsent(normalizeProcessName(process.getProcess()), process.getId());
            processIdByName.putIfAbsent(normalizeProcessName(process.getProcessCode()), process.getId());
        }

        return java.util.Arrays.stream(processText.split("[,;；\\n]+"))
                .map(String::trim)
                .filter(value -> !value.isEmpty())
                .map(this::normalizeProcessName)
                .map(processIdByName::get)
                .filter(java.util.Objects::nonNull)
                .toList();
    }

    private String normalizeProcessName(String value) {
        if (value == null) {
            return "";
        }
        return Normalizer.normalize(value.trim().toLowerCase(Locale.ROOT), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .replaceAll("\\s+", " ");
    }

    @Transactional
    public ProductionReportResponse updateReport(Long id, ProductionCalculationRequest request, String username) {
        DailyProductionReport entity = reportRepository.findForUpdate(id)
                .orElseThrow(() -> new IllegalArgumentException("Report not found: " + id));
        assertCanModifyReport(entity, username);
        ProductionCalculationRequest effectiveRequest = withEffectiveCycleTime(request);

        Shift shift = getOrCreateShift(effectiveRequest);
        final Integer effectiveShiftMinutes = shift.getStandardTimeMinutes();

        Line line = lineRepository.findByLineCode(effectiveRequest.lineCode())
                .orElseGet(() -> masterDataService.upsertLine(effectiveRequest.lineCode(), effectiveRequest.lineCode()));
        Product product = productRepository.findByPartNumber(effectiveRequest.partNumber())
                .orElseGet(() -> masterDataService.upsertProduct(effectiveRequest.partNumber(), effectiveRequest.partName(), null, effectiveRequest.cycleTimeSeconds()));

        entity.setReportDate(effectiveRequest.reportDate() != null ? effectiveRequest.reportDate() : AppClock.today());
        entity.setLine(line);
        entity.setShift(shift);
        entity.setMachineCode(effectiveRequest.machineCode());
        entity.setProduct(product);
        entity.setProcessIds(joinProcessIds(effectiveRequest.processIds()));
        entity.setTotalOperatingMinutes(effectiveRequest.totalOperatingMinutes());
        entity.setDowntimeMinutes(effectiveRequest.downtimeMinutes());
        entity.setInputQuantity(effectiveRequest.inputQuantity());
        entity.setGoodQuantity(effectiveRequest.goodQuantity());
        entity.setDefectQuantity(effectiveRequest.defectQuantity());
        entity.setInternalDefectQuantity(effectiveRequest.internalDefectQuantity());
        entity.setExternalDefectQuantity(effectiveRequest.externalDefectQuantity());
        entity.setCompany(effectiveRequest.company());
        entity.setLotNo(effectiveRequest.lotNo());
        entity.setResponsibleLeader(effectiveRequest.responsibleLeader());
        entity.setEmploymentStatus(normalizeEmploymentStatus(effectiveRequest.employmentStatus()));
        entity.setDowntimeReason(effectiveRequest.downtimeReason());

        ProductionCalculationResponse calculated = formulaService.calculate(effectiveRequest, effectiveShiftMinutes);
        ProductionCalculationResponse effective = mergeCalculated(calculated, effectiveRequest);
        applyCalculatedFields(entity, effective);

        DailyProductionReport saved = reportRepository.save(entity);
        replaceReportLots(saved, effectiveRequest.lotRows());
        replaceReportDowntimes(saved, effectiveRequest.downtimeRows(), effectiveRequest.downtimeReason(), effectiveRequest.downtimeMinutes());
        return toResponse(saved, effective);
    }

    @Transactional
    public void deleteReportsByIds(java.util.List<Long> ids, String username) {
        if (ids == null || ids.isEmpty()) return;
        List<DailyProductionReport> reports = reportRepository.findAllForUpdate(ids);
        if (reports.size() != ids.size()) {
            throw new IllegalArgumentException("Some reports were not found.");
        }
        reports.forEach(report -> assertCanModifyReport(report, username));
        ids.forEach(id -> {
            reportDowntimeRepository.deleteByReportId(id);
            reportLotRepository.deleteByReportId(id);
        });
        reportRepository.deleteAllById(ids);
    }

    @Transactional
    public void confirmReport(Long id, String username) {
        User leader = username == null ? null : userRepository.findByUsername(username).orElse(null);
        if (leader == null || !leader.isActive() || leader.getRole() != Role.ROLE_LEADER) {
            throw new AccessDeniedException("Chỉ cán bộ phụ trách có quyền xác nhận báo cáo.");
        }
        DailyProductionReport report = reportRepository.findForUpdate(id)
                .orElseThrow(() -> new IllegalArgumentException("Report not found: " + id));
        String responsible = normalizePersonText(report.getResponsibleLeader());
        if (responsible.isBlank() || !(responsible.equals(normalizePersonText(leader.getUsername()))
                || responsible.equals(normalizePersonText(leader.getFullName())))) {
            throw new AccessDeniedException("Bạn không phải cán bộ phụ trách của báo cáo này.");
        }
        if (report.getConfirmedAt() == null) {
            report.setConfirmedBy(leader.getUsername());
            report.setConfirmedAt(AppClock.now());
            reportRepository.save(report);
        }
    }

    @Transactional
    public List<ProductionReportResponse> importReports(MultipartFile file, String createdBy) {
        try (Workbook workbook = WorkbookFactory.create(file.getInputStream())) {
            Sheet sheet = workbook.getSheetAt(0);
            if (sheet == null) {
                throw new IllegalArgumentException("Excel file does not contain any sheet.");
            }

            Row headerRow = findHeaderRow(sheet, 10);
            if (headerRow == null) {
                throw new IllegalArgumentException("Excel file does not contain a recognizable header row.");
            }

            Map<String, Integer> headerIndex = buildHeaderIndex(headerRow);
            if (headerIndex.isEmpty()) {
                throw new IllegalArgumentException("Excel header row could not be mapped to import fields.");
            }
            LOG.info("Built header index: {}", headerIndex);
            List<ProductionReportResponse> importedReports = new ArrayList<>();

            int firstDataRow = headerRow.getRowNum() + 1;
            for (int rowIndex = firstDataRow; rowIndex <= sheet.getLastRowNum(); rowIndex++) {
                Row row = sheet.getRow(rowIndex);
                if (row == null || isRowEmpty(row)) {
                    continue;
                }
                int blockLastRow = resolveImportBlockLastRow(sheet, rowIndex, headerIndex);

                // debug: show parsed values for key columns to detect swapped mapping
                BigDecimal dbgCycle = parseBigDecimal(getCell(row, headerIndex.getOrDefault("cycleTimeSeconds", -1)));
                Integer dbgTotalOp = parseInteger(getCell(row, headerIndex.getOrDefault("totalOperatingMinutes", -1)));
                BigDecimal dbgTarget = parseBigDecimal(getCell(row, headerIndex.getOrDefault("dailyTargetQuantity", -1)));
                BigDecimal dbgAvailability = parseBigDecimal(getCell(row, headerIndex.getOrDefault("availabilityRate", -1)));
                BigDecimal dbgEfficiency = parseBigDecimal(getCell(row, headerIndex.getOrDefault("productionEfficiency", -1)));
                Integer dbgInput = parseInteger(getCell(row, headerIndex.getOrDefault("inputQuantity", -1)));
                Integer dbgGood = parseInteger(getCell(row, headerIndex.getOrDefault("goodQuantity", -1)));
                Integer dbgDowntime = resolveImportedDowntimeMinutes(row, headerIndex);
                LOG.info("ROW[{}] parsed: cycle={} , totalOp={} , downtime={} , target={} , availability={} , efficiency={} , input={} , good={}", rowIndex, dbgCycle, dbgTotalOp, dbgDowntime, dbgTarget, dbgAvailability, dbgEfficiency, dbgInput, dbgGood);

                String importedPartNumber = parseString(getCell(row, headerIndex.getOrDefault("partNumber", -1)));
                String importedProcessText = parseString(getCell(row, headerIndex.getOrDefault("processIds", -1)));
                String importedOperatorName = parseString(getCell(row, headerIndex.getOrDefault("operatorName", -1)));
                List<ProductionReportLotDto> importedLotRows = resolveImportedLotRows(sheet, rowIndex, blockLastRow, headerIndex);
                Integer importedDowntimeMinutes = resolveImportedDowntimeMinutes(row, headerIndex);
                String importedDowntimeReason = parseString(getCell(row, headerIndex.getOrDefault("downtimeReason", -1)));
                List<ProductionReportDowntimeDto> importedDowntimeRows = resolveImportedDowntimeRows(sheet, rowIndex, blockLastRow, headerIndex, importedDowntimeReason, importedDowntimeMinutes);
                Integer importedInputQuantity = firstNonNull(sumLotInputQuantity(importedLotRows), parseIntegerTotal(getCell(row, headerIndex.getOrDefault("inputQuantity", -1))));
                Integer importedGoodQuantity = firstNonNull(sumLotGoodQuantity(importedLotRows), parseIntegerTotal(getCell(row, headerIndex.getOrDefault("goodQuantity", -1))));
                Integer importedDefectQuantity = firstNonNull(sumLotDefectQuantity(importedLotRows), resolveImportedDefectQuantity(row, headerIndex));
                Integer importedInternalDefectQuantity = firstNonNull(sumLotInternalDefectQuantity(importedLotRows), parseIntegerTotal(getCell(row, headerIndex.getOrDefault("internalDefectQuantity", -1))));
                Integer importedExternalDefectQuantity = firstNonNull(sumLotExternalDefectQuantity(importedLotRows), parseIntegerTotal(getCell(row, headerIndex.getOrDefault("externalDefectQuantity", -1))));
                String importedLotNo = joinImportedLotNos(importedLotRows, parseString(getCell(row, headerIndex.getOrDefault("lotNo", -1))));

                ProductionCalculationRequest request = new ProductionCalculationRequest(
                    parseLocalDate(getCell(row, headerIndex.getOrDefault("reportDate", -1))),
                    parseString(getCell(row, headerIndex.getOrDefault("lineCode", -1))),
                    parseString(getCell(row, headerIndex.getOrDefault("shiftName", -1))),
                    parseString(getCell(row, headerIndex.getOrDefault("machineCode", -1))),
                    importedPartNumber,
                    parseString(getCell(row, headerIndex.getOrDefault("partName", -1))),
                    parseBigDecimal(getCell(row, headerIndex.getOrDefault("cycleTimeSeconds", -1))),
                    resolveImportedProcessIds(importedPartNumber, importedProcessText),
                    parseInteger(getCell(row, headerIndex.getOrDefault("totalOperatingMinutes", -1))),
                    importedDowntimeMinutes,
                    importedInputQuantity,
                    importedGoodQuantity,
                    importedDefectQuantity,
                    importedInternalDefectQuantity,
                    importedExternalDefectQuantity,
                    parseString(getCell(row, headerIndex.getOrDefault("company", -1))),
                    importedLotNo,
                    parseString(getCell(row, headerIndex.getOrDefault("responsibleLeader", -1))),
                    normalizeEmploymentStatus(parseString(getCell(row, headerIndex.getOrDefault("employmentStatus", -1)))),
                    importedDowntimeReason,
                    parseString(getCell(row, headerIndex.getOrDefault("responsibility", -1))),
                    parsePercentPoints(getCell(row, headerIndex.getOrDefault("deductionPercent", -1))),
                    // optional calculated/override fields from import
                    parseInteger(getCell(row, headerIndex.getOrDefault("shiftStandardTimeMinutes", -1))),
                    parseBigDecimal(getCell(row, headerIndex.getOrDefault("dailyTargetQuantity", -1))),
                    // Formula-only fields are recalculated server-side to avoid stale Excel cached values.
                    null,
                    parseBigDecimal(getCell(row, headerIndex.getOrDefault("productionEfficiency", -1))),
                    null,
                    parseBigDecimal(getCell(row, headerIndex.getOrDefault("availabilityRate", -1))),
                    parseBigDecimal(getCell(row, headerIndex.getOrDefault("performanceRate", -1))),
                    parseBigDecimal(getCell(row, headerIndex.getOrDefault("qualityRate", -1))),
                    parseBigDecimal(getCell(row, headerIndex.getOrDefault("oee", -1))),
                    parseString(getCell(row, headerIndex.getOrDefault("evaluationLabel", -1))),
                    importedLotRows,
                    importedDowntimeRows
                );

                LocalDateTime confirmedAt = resolveImportedConfirmation(row, headerIndex, request.responsibleLeader(), createdBy);
                ProductionReportResponse imported = createReport(
                        request,
                        resolveImportedCreatedBy(importedOperatorName, createdBy),
                        parseImportedCreatedAt(row, headerIndex),
                        confirmedAt == null ? null : createdBy,
                        confirmedAt
                );
                importedReports.add(imported);
                rowIndex = blockLastRow;
            }

            return importedReports;
        } catch (IOException e) {
            throw new IllegalStateException("Failed to import Excel file", e);
        }
    }

    private Map<String, Integer> buildHeaderIndex(Row headerRow) {
        DataFormatter formatter = new DataFormatter();
        Map<String, Integer> indexMap = new HashMap<>();
        LOG.debug("Import header mapping: starting");
        LOG.debug("Using header row index: {}", headerRow.getRowNum());
        for (Cell cell : headerRow) {
            String rawHeader = formatter.formatCellValue(cell).trim();
            String header = normalizeHeader(rawHeader);
            LOG.debug("Header found: '{}' -> '{}' @{}", rawHeader, header, cell.getColumnIndex());
            if (header.isEmpty()) {
                continue;
            }
            String fieldKey = mapHeaderKey(header);
            if (fieldKey != null) {
                indexMap.put(fieldKey, cell.getColumnIndex());
                LOG.debug("Mapped header column {} ('{}') to field '{}'", cell.getColumnIndex(), rawHeader, fieldKey);
            } else {
                LOG.debug("No mapping for header column {} ('{}')", cell.getColumnIndex(), rawHeader);
            }
        }
        // additionally log full header cell list for diagnosing merged/multi-line headers
        StringBuilder sb = new StringBuilder();
        for (Cell cell : headerRow) {
            sb.append("[col=").append(cell.getColumnIndex()).append(",val='").append(formatter.formatCellValue(cell).trim()).append("']");
        }
        LOG.debug("Header row cells: {}", sb.toString());
        applyProductionBoardFallbackHeaderIndex(headerRow, indexMap);
        return indexMap;
    }

    private void applyProductionBoardFallbackHeaderIndex(Row headerRow, Map<String, Integer> indexMap) {
        if (headerRow.getLastCellNum() < 23) {
            return;
        }
        DataFormatter formatter = new DataFormatter();

        int startOffset = "createdAt".equals(mapHeaderKey(normalizeHeader(formatter.formatCellValue(headerRow.getCell(0))))) ? 1 : 0;
        if (startOffset > 0) {
            indexMap.put("createdAt", 0);
        }

        indexMap.put("reportDate", startOffset);
        indexMap.put("lineCode", startOffset + 1);
        indexMap.put("shiftName", startOffset + 2);
        indexMap.put("machineCode", startOffset + 3);
        indexMap.put("company", startOffset + 4);
        String operatorHeader = normalizeHeader(formatter.formatCellValue(headerRow.getCell(startOffset + 5)));
        String statusHeader = normalizeHeader(formatter.formatCellValue(headerRow.getCell(startOffset + 6)));
        int statusOffset = "employmentStatus".equals(mapHeaderKey(statusHeader)) ? 1 : 0;
        if (statusOffset > 0) {
            indexMap.put("employmentStatus", startOffset + 6);
        }
        String leaderHeader = normalizeHeader(formatter.formatCellValue(headerRow.getCell(startOffset + 6 + statusOffset)));
        int peopleOffset = "operatorName".equals(mapHeaderKey(operatorHeader)) || "responsibleLeader".equals(mapHeaderKey(leaderHeader)) ? 2 : 0;
        if (peopleOffset > 0) {
            indexMap.put("operatorName", startOffset + 5);
            indexMap.put("responsibleLeader", startOffset + 6 + statusOffset);
        }
        peopleOffset += statusOffset;
        indexMap.put("partNumber", startOffset + 5 + peopleOffset);
        indexMap.put("partName", startOffset + 6 + peopleOffset);

        String operationHeader = normalizeHeader(formatter.formatCellValue(headerRow.getCell(startOffset + 7 + peopleOffset)));
        boolean hasOperationColumn = operationHeader.equals("op") || operationHeader.contains("工序");
        int offset = hasOperationColumn ? 1 : 0;
        int baseOffset = peopleOffset + offset;
        if (hasOperationColumn) {
            indexMap.put("processIds", startOffset + 7 + peopleOffset);
        }
        indexMap.put("cycleTimeSeconds", startOffset + 7 + baseOffset);
        indexMap.put("totalOperatingMinutes", startOffset + 8 + baseOffset);
        indexMap.put("downtimeMinutes", startOffset + 9 + baseOffset);
        indexMap.put("downtimeReason", startOffset + 10 + baseOffset);
        String downtimeRowMinutesHeader = normalizeHeader(formatter.formatCellValue(headerRow.getCell(startOffset + 11 + baseOffset)));
        int downtimeOffset = "downtimeRowMinutes".equals(mapHeaderKey(downtimeRowMinutesHeader)) ? 1 : 0;
        if (downtimeOffset > 0) {
            indexMap.put("downtimeRowMinutes", startOffset + 11 + baseOffset);
        }
        indexMap.put("shiftStandardTimeMinutes", startOffset + 11 + baseOffset + downtimeOffset);
        String dailyTargetDayHeader = normalizeHeader(formatter.formatCellValue(headerRow.getCell(startOffset + 12 + baseOffset + downtimeOffset)));
        int dailyTargetDayOffset = isDailyTargetDayHeader(dailyTargetDayHeader) ? 1 : 0;
        if (dailyTargetDayOffset > 0) {
            indexMap.put("dailyTargetDayQuantity", startOffset + 12 + baseOffset + downtimeOffset);
        }
        indexMap.put("dailyTargetQuantity", startOffset + 12 + baseOffset + downtimeOffset + dailyTargetDayOffset);
        indexMap.put("inputQuantity", startOffset + 13 + baseOffset + downtimeOffset + dailyTargetDayOffset);
        indexMap.put("goodQuantity", startOffset + 14 + baseOffset + downtimeOffset + dailyTargetDayOffset);

        int metricOffset = baseOffset + downtimeOffset + dailyTargetDayOffset;
        String defectOrInternalHeader = normalizeHeader(formatter.formatCellValue(headerRow.getCell(startOffset + 15 + metricOffset)));
        boolean firstDefectColumnIsInternal = isInternalDefectHeader(defectOrInternalHeader);
        if (firstDefectColumnIsInternal) {
            indexMap.put("internalDefectQuantity", startOffset + 15 + metricOffset);
            indexMap.put("externalDefectQuantity", startOffset + 16 + metricOffset);
            metricOffset += 2;
        } else {
            indexMap.put("defectQuantity", startOffset + 15 + metricOffset);
            metricOffset += 1;
            String internalDefectHeader = normalizeHeader(formatter.formatCellValue(headerRow.getCell(startOffset + 15 + metricOffset)));
            boolean hasDefectSplitColumns = isInternalDefectHeader(internalDefectHeader);
            if (hasDefectSplitColumns) {
                indexMap.put("internalDefectQuantity", startOffset + 15 + metricOffset);
                indexMap.put("externalDefectQuantity", startOffset + 16 + metricOffset);
                metricOffset += 2;
            }
        }

        String lotNoHeader = normalizeHeader(formatter.formatCellValue(headerRow.getCell(startOffset + 15 + metricOffset)));
        if ("lotNo".equals(mapHeaderKey(lotNoHeader))) {
            indexMap.put("lotNo", startOffset + 15 + metricOffset);
            metricOffset++;
        }

        String responsibilityHeader = normalizeHeader(formatter.formatCellValue(headerRow.getCell(startOffset + 15 + metricOffset)));
        if ("responsibility".equals(mapHeaderKey(responsibilityHeader))) {
            indexMap.put("responsibility", startOffset + 15 + metricOffset);
            metricOffset++;
        }
        String deductionHeader = normalizeHeader(formatter.formatCellValue(headerRow.getCell(startOffset + 15 + metricOffset)));
        if ("deductionPercent".equals(mapHeaderKey(deductionHeader))) {
            indexMap.put("deductionPercent", startOffset + 15 + metricOffset);
            metricOffset++;
        }
        indexMap.put("productionEfficiency", startOffset + 15 + metricOffset);
        String dailyTargetEfficiencyHeader = normalizeHeader(formatter.formatCellValue(headerRow.getCell(startOffset + 16 + metricOffset)));
        int dailyTargetEfficiencyOffset = isDailyTargetEfficiencyHeader(dailyTargetEfficiencyHeader) ? 1 : 0;
        if (dailyTargetEfficiencyOffset > 0) {
            indexMap.put("dailyTargetEfficiency", startOffset + 16 + metricOffset);
        }
        indexMap.put("availabilityRate", startOffset + 16 + metricOffset + dailyTargetEfficiencyOffset);
        indexMap.put("performanceRate", startOffset + 17 + metricOffset + dailyTargetEfficiencyOffset);
        indexMap.put("qualityRate", startOffset + 18 + metricOffset + dailyTargetEfficiencyOffset);
        indexMap.put("oee", startOffset + 19 + metricOffset + dailyTargetEfficiencyOffset);
        indexMap.put("evaluationLabel", startOffset + 20 + metricOffset + dailyTargetEfficiencyOffset);
    }

    private boolean isDailyTargetDayHeader(String header) {
        return header != null && (header.contains("每日目標") || header.contains("muc tieu ngay") || header.contains("daily target"));
    }

    private boolean isDailyTargetEfficiencyHeader(String header) {
        return header != null && (header.contains("每日目標效率") || header.contains("hieu suat muc tieu ngay") || header.contains("daily target efficiency"));
    }

    private boolean isInternalDefectHeader(String header) {
        return header != null && (header.contains("內製") || header.contains("内製") || header.contains("noi che") || header.contains("noi bo") || header.contains("internal"));
    }

    private Row findHeaderRow(Sheet sheet, int maxHeaderScanRows) {
        int lastRow = Math.min(maxHeaderScanRows, sheet.getLastRowNum());
        Row bestRow = null;
        int bestScore = 0;
        for (int rowIndex = 0; rowIndex <= lastRow; rowIndex++) {
            Row row = sheet.getRow(rowIndex);
            if (row == null) {
                continue;
            }
            int score = countKnownHeaders(row);
            if (score > bestScore) {
                bestScore = score;
                bestRow = row;
            }
        }
        return bestScore >= 3 ? bestRow : null;
    }

    private int countKnownHeaders(Row headerRow) {
        DataFormatter formatter = new DataFormatter();
        int count = 0;
        for (Cell cell : headerRow) {
            String header = normalizeHeader(formatter.formatCellValue(cell));
            if (!header.isEmpty() && mapHeaderKey(header) != null) {
                count++;
            }
        }
        return count;
    }

    private String mapHeaderKey(String header) {
        if (header.contains("confirmed at") || header.contains("thoi diem xac nhan") || header.contains("thoi điem xac nhan") || header.contains("ngay gio xac nhan") || header.contains("確認時間")) {
            return "confirmedAt";
        }
        if (header.contains("confirmed by") || header.contains("nguoi xac nhan") || header.contains("確認人")) {
            return "confirmedBy";
        }
        if (header.contains("confirmation status") || header.contains("trang thai xac nhan") || header.contains("確認狀態")) {
            return "confirmationStatus";
        }
        if (header.contains("gio nhap") || header.contains("thoi gian nhap") || header.contains("輸入時間")
                || header.contains("输入时间") || header.contains("entry time") || header.contains("input time")
                || header.contains("created at") || header.contains("created time")) {
            return "createdAt";
        }
        if (header.contains("工序") || header.contains("cong doan") || header.equals("op") || header.equals("process")) {
            return "processIds";
        }
        if (header.contains("muc tieu") || header.contains("每日目標") || header.contains("目標") || header.contains("daily target") || header.contains("target qty") || header.contains("target quantity")) {
            return "dailyTargetQuantity";
        }
        if (header.contains("ngày") || header.contains("日期") || header.contains("report date") || header.contains("date")) {
            return "reportDate";
        }
        if (header.contains("chuyền") || header.contains("線別") || header.equals("line") || header.contains("line code") || header.contains("linecode") || header.contains("line no") || header.contains("line id")) {
            return "lineCode";
        }
        if (header.contains("班別") || header.equals("班別") || header.contains("班別") || header.contains("班別")) {
            return "shiftName";
        }
        if (header.contains("mã máy") || header.contains("機台") || header.contains("máy") || header.contains("machine code") || header.equals("machine") || header.contains("machine no") || header.contains("machine id")) {
            return "machineCode";
        }
        if (header.contains("công ty") || header.contains("khach hang") || header.contains("客戶") || header.contains("客户") || header.contains("公司") || header.equals("company") || header.equals("customer")) {
            return "company";
        }
        if (header.contains("lot") || header.contains("lotno") || header.contains("lot no") || header.contains("lot number") || header.contains("lô") || header.contains("lo hang")) {
            return "lotNo";
        }
        if (header.contains("作員") || header.contains("作業員") || header.contains("nhan vien thao tac") || header.contains("operator")) {
            return "operatorName";
        }
        if (header.contains("負責幹部") || header.contains("負責干部") || header.contains("can bo phu trach") || header.contains("leader") || header.contains("supervisor")) {
            return "responsibleLeader";
        }
        if (header.contains("工作狀態") || header.contains("工作状态") || header.contains("trang thai lam viec") || header.contains("employment status") || header.contains("work status")) {
            return "employmentStatus";
        }
        if (header.contains("mã hàng") || header.contains("料號") || header.contains("part number") || header.contains("partnumber") || header.equals("part") || header.contains("pn")) {
            return "partNumber";
        }
        if (header.contains("tên hàng") || header.contains("品名") || header.contains("part name") || header.contains("product name") || header.contains("product") || header.equals("partname")) {
            return "partName";
        }
        if (header.contains("c t") || header.contains("cycle") || header.contains("c/t") || header.contains("ct") || header.contains("秒") || header.contains("cycle time")) {
            return "cycleTimeSeconds";
        }
        if (header.contains("tổng giờ chạy") || header.contains("總動時間") || header.contains("tổng tg") || header.contains("working") || header.contains("run time") || header.contains("operating") || header.contains("稼働時間") || header.contains("稼動時間") || header.contains("runtime") || header.contains("operating time")) {
            return "totalOperatingMinutes";
        }
        if (header.contains("thoi gian") || header.contains("停機時間")) {
            return "downtimeRowMinutes";
        }
        if (header.contains("tg dung") || (header.contains("停機") && (header.contains("分") || header.contains("分鐘"))) || header.contains("downtime") || header.contains("stop time") || header.contains("stop") || header.contains("down time")) {
            return "downtimeMinutes";
        }
        if (header.contains("lý do") || header.contains("原因") || header.contains("reason") || header.contains("cause") || header.contains("note")) {
            return "downtimeReason";
        }
        if (header.contains("\u8cac\u4efb") || header.contains("trach nhiem") || header.contains("responsibility")) {
            return "responsibility";
        }
        if (header.contains("\u6263\u9ede\u6578") || header.contains("\u6263\u70b9\u6570") || header.contains("% tru") || header.contains("deduction") || header.contains("deduct")) {
            return "deductionPercent";
        }
        if (header.contains("標準時間") || header.contains("標準") || header.contains("shift standard") || header.contains("standard time") || header.contains("standard minutes") || header.contains("shift standard time")) {
            return "shiftStandardTimeMinutes";
        }
        if (header.contains("投入數") || header.contains("sl nhập") || header.contains("input") || header.contains("input qty") || header.contains("input quantity")) {
            return "inputQuantity";
        }
        if (header.contains("良品數") || header.contains("sl đạt") || header.contains("good") || header.contains("good qty") || header.contains("good quantity")) {
            return "goodQuantity";
        }
        if (header.contains("內製") || header.contains("内製") || header.contains("noi che") || header.contains("nội chế") || header.contains("internal")) {
            return "internalDefectQuantity";
        }
        if (header.contains("外製") || header.contains("外制") || header.contains("ngoai che") || header.contains("ngoại chế") || header.contains("external")) {
            return "externalDefectQuantity";
        }
        if (header.contains("不良數") || header.contains("sl lỗi") || header.contains("defect") || header.contains("reject") || header.contains("bad")) {
            return "defectQuantity";
        }
        if (isDailyTargetEfficiencyHeader(header)) {
            return "dailyTargetEfficiency";
        }
        if (isDailyTargetDayHeader(header)) {
            return "dailyTargetDayQuantity";
        }
        if (header.contains("mục tiêu") || header.contains("實際目標") || header.contains("实际目标") || header.contains("目標") || header.contains("target") || header.contains("target qty") || header.contains("target quantity") || header.contains("target amount") || header.contains("target value") || header.contains("muc tieu")) {
            return "dailyTargetQuantity";
        }
        if (header.contains("hiệu suất") || header.contains("生產效率") || header.contains("productionEfficiency") || header.contains("efficiency") || header.contains("eff") || header.contains("productivity") || header.contains("efficiency rate") || header.contains("production rate") || header.contains("hieu suat")) {
            return "productionEfficiency";
        }
        if (header.contains("稼動率") || header.contains("稼働率") || header.contains("availability") || header.contains("avail") || header.contains("availability rate") || header.contains("uptime") || header.contains("utilization") || header.contains("availability %") || header.contains("availability percent") || header.contains("tỉ lệ sẵn sàng") || header.contains("độ khả dụng") || header.contains("độ sẵn sàng") || header.contains("稼 動 率") || header.contains("稼動 率") || header.contains("稼働 率")) {
            return "availabilityRate";
        }
        if (header.contains("性能率") || header.contains("性 能 率")|| header.contains("性 能率")|| header.contains("性能 率")|| header.contains("性能率") || header.contains("performance") || header.contains("performance rate") || header.contains("performance %") || header.contains("throughput") || header.contains("tốc độ")) {
            return "performanceRate";
        }
        if (header.contains("良品率") || header.contains("quality") || header.contains("tỉ lệ chất") || header.contains("qr") || header.contains("quality rate") || header.contains("yield") || header.contains("good rate") || header.contains("good yield") || header.contains("tỉ lệ đạt") || header.contains("良品 率")) {
            return "qualityRate";
        }
        if (header.contains("oee")) {
            return "oee";
        }
        if (header.contains("đánh giá") || header.contains("評價") || header.contains("evaluation") || header.contains("status") || header.contains("remark") || header.contains("comment") || header.contains("rating") || header.contains("result") || header.contains("note") || header.contains("điểm") || header.contains("đánh gia")) {
            return "evaluationLabel";
        }
        return null;
    }

    private String normalizeHeader(String header) {
        if (header == null) return "";
        String normalized = Normalizer.normalize(header.trim().toLowerCase(Locale.ROOT), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "");
        return normalized
                .replaceAll("[\u3000\uFEFF]", " ")
                .replaceAll("[\\p{Punct}&&[^%]]", " ")
                .replaceAll("\\s+", " ")
                .trim();
    }

    private boolean isRowEmpty(Row row) {
        DataFormatter formatter = new DataFormatter();
        for (Cell cell : row) {
            if (!formatter.formatCellValue(cell).trim().isEmpty()) {
                return false;
            }
        }
        return true;
    }

    private int resolveImportBlockLastRow(Sheet sheet, int rowIndex, Map<String, Integer> headerIndex) {
        int reportDateColumn = headerIndex.getOrDefault("reportDate", 0);
        for (CellRangeAddress region : sheet.getMergedRegions()) {
            if (region.getFirstColumn() == reportDateColumn
                    && region.getLastColumn() == reportDateColumn
                    && rowIndex >= region.getFirstRow()
                    && rowIndex <= region.getLastRow()) {
                return region.getLastRow();
            }
        }
        return rowIndex;
    }

    private List<ProductionReportLotDto> resolveImportedLotRows(Sheet sheet, int firstRowIndex, int lastRowIndex, Map<String, Integer> headerIndex) {
        if (lastRowIndex <= firstRowIndex) {
            return resolveImportedLotRows(sheet.getRow(firstRowIndex), headerIndex);
        }

        List<ProductionReportLotDto> lots = new ArrayList<>();
        for (int rowIndex = firstRowIndex; rowIndex <= lastRowIndex; rowIndex++) {
            Row row = sheet.getRow(rowIndex);
            if (row == null) {
                continue;
            }
            ProductionReportLotDto lot = importedSingleLineLot(row, headerIndex);
            if (hasLotData(lot)) {
                lots.add(lot);
            }
        }
        return lots.isEmpty() ? resolveImportedLotRows(sheet.getRow(firstRowIndex), headerIndex) : lots;
    }

    private ProductionReportLotDto importedSingleLineLot(Row row, Map<String, Integer> headerIndex) {
        Integer inputQuantity = parseInteger(getCell(row, headerIndex.getOrDefault("inputQuantity", -1)));
        Integer goodQuantity = parseInteger(getCell(row, headerIndex.getOrDefault("goodQuantity", -1)));
        Integer defectQuantity = parseInteger(getCell(row, headerIndex.getOrDefault("defectQuantity", -1)));
        Integer internalDefectQuantity = parseInteger(getCell(row, headerIndex.getOrDefault("internalDefectQuantity", -1)));
        Integer externalDefectQuantity = parseInteger(getCell(row, headerIndex.getOrDefault("externalDefectQuantity", -1)));
        if (defectQuantity == null && (internalDefectQuantity != null || externalDefectQuantity != null)) {
            defectQuantity = number(internalDefectQuantity) + number(externalDefectQuantity);
        }
        if (goodQuantity == null && inputQuantity != null && defectQuantity != null) {
            goodQuantity = Math.max(inputQuantity - defectQuantity, 0);
        }
        return new ProductionReportLotDto(
                null,
                parseString(getCell(row, headerIndex.getOrDefault("lotNo", -1))),
                inputQuantity,
                goodQuantity,
                defectQuantity,
                internalDefectQuantity,
                externalDefectQuantity
        );
    }

    private List<ProductionReportLotDto> resolveImportedLotRows(Row row, Map<String, Integer> headerIndex) {
        List<String> lotNos = parseTextLines(getCell(row, headerIndex.getOrDefault("lotNo", -1)));
        List<Integer> inputQuantities = parseIntegerLines(getCell(row, headerIndex.getOrDefault("inputQuantity", -1)));
        List<Integer> goodQuantities = parseIntegerLines(getCell(row, headerIndex.getOrDefault("goodQuantity", -1)));
        List<Integer> defectQuantities = parseIntegerLines(getCell(row, headerIndex.getOrDefault("defectQuantity", -1)));
        List<Integer> internalDefectQuantities = parseIntegerLines(getCell(row, headerIndex.getOrDefault("internalDefectQuantity", -1)));
        List<Integer> externalDefectQuantities = parseIntegerLines(getCell(row, headerIndex.getOrDefault("externalDefectQuantity", -1)));

        int count = maxSize(lotNos, inputQuantities, goodQuantities, defectQuantities, internalDefectQuantities, externalDefectQuantities);
        if (count == 0 || (count == 1 && lotNos.isEmpty())) {
            return java.util.Collections.emptyList();
        }

        List<ProductionReportLotDto> lots = new ArrayList<>();
        for (int index = 0; index < count; index++) {
            Integer inputQuantity = valueAt(inputQuantities, index);
            Integer internalDefectQuantity = valueAt(internalDefectQuantities, index);
            Integer externalDefectQuantity = valueAt(externalDefectQuantities, index);
            Integer defectQuantity = valueAt(defectQuantities, index);
            if (defectQuantity == null && (internalDefectQuantity != null || externalDefectQuantity != null)) {
                defectQuantity = number(internalDefectQuantity) + number(externalDefectQuantity);
            }
            Integer goodQuantity = valueAt(goodQuantities, index);
            if (goodQuantity == null && inputQuantity != null && defectQuantity != null) {
                goodQuantity = Math.max(inputQuantity - defectQuantity, 0);
            }

            ProductionReportLotDto lot = new ProductionReportLotDto(
                    null,
                    valueAt(lotNos, index),
                    inputQuantity,
                    goodQuantity,
                    defectQuantity,
                    internalDefectQuantity,
                    externalDefectQuantity
            );
            if (hasLotData(lot)) {
                lots.add(lot);
            }
        }
        return lots;
    }

    private List<ProductionReportDowntimeDto> resolveImportedDowntimeRows(Row row, Map<String, Integer> headerIndex, String downtimeReason, Integer downtimeMinutes) {
        if (!headerIndex.containsKey("downtimeRowMinutes")) {
            return fallbackDowntimeRows(downtimeReason, downtimeMinutes);
        }

        List<String> reasons = parseTextLines(getCell(row, headerIndex.getOrDefault("downtimeReason", -1)));
        List<Integer> minutes = parseIntegerLines(getCell(row, headerIndex.getOrDefault("downtimeRowMinutes", -1)));
        int count = maxSize(reasons, minutes);
        if (count == 0) {
            return fallbackDowntimeRows(downtimeReason, downtimeMinutes);
        }

        List<ProductionReportDowntimeDto> downtimes = new ArrayList<>();
        for (int index = 0; index < count; index++) {
            ProductionReportDowntimeDto downtime = new ProductionReportDowntimeDto(
                    null,
                    null,
                    valueAt(reasons, index),
                    valueAt(minutes, index),
                    null
            );
            if (hasDowntimeData(downtime)) {
                downtimes.add(downtime);
            }
        }
        return downtimes;
    }

    private List<ProductionReportDowntimeDto> resolveImportedDowntimeRows(
            Sheet sheet,
            int firstRowIndex,
            int lastRowIndex,
            Map<String, Integer> headerIndex,
            String downtimeReason,
            Integer downtimeMinutes
    ) {
        if (lastRowIndex <= firstRowIndex) {
            return resolveImportedDowntimeRows(sheet.getRow(firstRowIndex), headerIndex, downtimeReason, downtimeMinutes);
        }
        if (!headerIndex.containsKey("downtimeRowMinutes")) {
            return fallbackDowntimeRows(downtimeReason, downtimeMinutes);
        }

        List<ProductionReportDowntimeDto> downtimes = new ArrayList<>();
        for (int rowIndex = firstRowIndex; rowIndex <= lastRowIndex; rowIndex++) {
            Row row = sheet.getRow(rowIndex);
            if (row == null) {
                continue;
            }
            ProductionReportDowntimeDto downtime = new ProductionReportDowntimeDto(
                    null,
                    null,
                    parseString(getCell(row, headerIndex.getOrDefault("downtimeReason", -1))),
                    parseInteger(getCell(row, headerIndex.getOrDefault("downtimeRowMinutes", -1))),
                    parseString(getMergedAwareCell(sheet, row, headerIndex.getOrDefault("lotNo", -1)))
            );
            if (hasDowntimeData(downtime)) {
                downtimes.add(downtime);
            }
        }
        return downtimes.isEmpty() ? fallbackDowntimeRows(downtimeReason, downtimeMinutes) : downtimes;
    }

    private List<String> parseTextLines(Cell cell) {
        String text = parseString(cell);
        if (text == null) {
            return java.util.Collections.emptyList();
        }
        return java.util.Arrays.stream(text.split("[\\r\\n]+|\\s*[;；]\\s*"))
                .map(String::trim)
                .filter(value -> !value.isEmpty() && !"-".equals(value))
                .toList();
    }

    private List<Integer> parseIntegerLines(Cell cell) {
        String text = parseString(cell);
        if (text == null) {
            Integer singleValue = parseInteger(cell);
            return singleValue == null ? java.util.Collections.emptyList() : List.of(singleValue);
        }
        List<Integer> values = java.util.Arrays.stream(text.split("[\\r\\n]+|\\s*[;；]\\s*"))
                .map(String::trim)
                .filter(value -> !value.isEmpty() && !"-".equals(value))
                .map(this::parseIntegerText)
                .filter(value -> value != null)
                .toList();
        if (!values.isEmpty()) {
            return values;
        }
        Integer singleValue = parseInteger(cell);
        return singleValue == null ? java.util.Collections.emptyList() : List.of(singleValue);
    }

    private Integer parseIntegerTotal(Cell cell) {
        List<Integer> values = parseIntegerLines(cell);
        return values.isEmpty() ? null : values.stream().mapToInt(Integer::intValue).sum();
    }

    @SafeVarargs
    private final int maxSize(List<?>... lists) {
        int max = 0;
        for (List<?> list : lists) {
            if (list != null && list.size() > max) {
                max = list.size();
            }
        }
        return max;
    }

    private <T> T valueAt(List<T> values, int index) {
        return values != null && index >= 0 && index < values.size() ? values.get(index) : null;
    }

    private Integer sumLotInputQuantity(List<ProductionReportLotDto> lots) {
        return sumLotQuantity(lots, ProductionReportLotDto::inputQuantity);
    }

    private Integer sumLotGoodQuantity(List<ProductionReportLotDto> lots) {
        return sumLotQuantity(lots, ProductionReportLotDto::goodQuantity);
    }

    private Integer sumLotDefectQuantity(List<ProductionReportLotDto> lots) {
        return sumLotQuantity(lots, lot -> lot.defectQuantity() != null
                ? lot.defectQuantity()
                : number(lot.internalDefectQuantity()) + number(lot.externalDefectQuantity()));
    }

    private Integer sumLotInternalDefectQuantity(List<ProductionReportLotDto> lots) {
        return sumLotQuantity(lots, ProductionReportLotDto::internalDefectQuantity);
    }

    private Integer sumLotExternalDefectQuantity(List<ProductionReportLotDto> lots) {
        return sumLotQuantity(lots, ProductionReportLotDto::externalDefectQuantity);
    }

    private Integer sumLotQuantity(List<ProductionReportLotDto> lots, java.util.function.Function<ProductionReportLotDto, Integer> mapper) {
        if (lots == null || lots.isEmpty()) {
            return null;
        }
        return lots.stream().map(mapper).filter(value -> value != null).mapToInt(Integer::intValue).sum();
    }

    private <T> T firstNonNull(T first, T second) {
        return first != null ? first : second;
    }

    private String joinImportedLotNos(List<ProductionReportLotDto> lots, String fallback) {
        if (lots == null || lots.isEmpty()) {
            return fallback;
        }
        String joined = lots.stream()
                .map(ProductionReportLotDto::lotNo)
                .filter(value -> value != null && !value.isBlank())
                .collect(java.util.stream.Collectors.joining("； "));
        return joined.isBlank() ? fallback : joined;
    }

    private String parseString(Cell cell) {
        if (cell == null) return null;
        String value = new DataFormatter().formatCellValue(cell).trim();
        return value.isEmpty() ? null : value;
    }

    private String resolveImportedCreatedBy(String importedOperatorName, String fallbackCreatedBy) {
        if (importedOperatorName == null || importedOperatorName.isBlank()) {
            return fallbackCreatedBy;
        }

        String operatorText = importedOperatorName.trim();
        return userRepository.findByUsername(operatorText)
                .map(com.swico.swico.entity.User::getUsername)
                .orElseGet(() -> userRepository.findByActiveTrueOrderByFullNameAscUsernameAsc().stream()
                        .filter(user -> userTextMatches(operatorText, user.getUsername()) || userTextMatches(operatorText, user.getFullName()))
                        .findFirst()
                        .map(com.swico.swico.entity.User::getUsername)
                        .orElse(operatorText));
    }

    private boolean userTextMatches(String importedOperatorName, String accountText) {
        if (accountText == null || accountText.isBlank()) {
            return false;
        }

        String imported = normalizeComparableText(importedOperatorName);
        String account = normalizeComparableText(accountText);
        return imported.equals(account) || imported.contains(account) || account.contains(imported);
    }

    private String normalizeComparableText(String text) {
        if (text == null) {
            return "";
        }
        return Normalizer.normalize(text.trim().toLowerCase(Locale.ROOT), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .replaceAll("[\u3000\uFEFF]", " ")
                .replaceAll("[\\p{Punct}]", " ")
                .replaceAll("\\s+", " ")
                .trim();
    }

    private LocalDate parseLocalDate(Cell cell) {
        if (cell == null) return null;
        if (cell.getCellType() == CellType.NUMERIC && org.apache.poi.ss.usermodel.DateUtil.isCellDateFormatted(cell)) {
            return cell.getLocalDateTimeCellValue().toLocalDate();
        }
        String text = parseString(cell);
        if (text == null) return null;

        try {
            return LocalDate.parse(text);
        } catch (Exception ignored) {
        }
        try {
            return LocalDate.parse(text, DateTimeFormatter.ofPattern("yyyy/MM/dd"));
        } catch (Exception ignored) {
        }
        try {
            return LocalDate.parse(text, DateTimeFormatter.ofPattern("M/d/yyyy"));
        } catch (Exception ignored) {
        }
        return null;
    }

    private LocalDateTime parseLocalDateTime(Cell cell) {
        if (cell == null) return null;
        if (cell.getCellType() == CellType.NUMERIC && org.apache.poi.ss.usermodel.DateUtil.isCellDateFormatted(cell)) {
            return cell.getLocalDateTimeCellValue();
        }
        String text = parseString(cell);
        if (text == null) return null;

        for (DateTimeFormatter formatter : List.of(
                DateTimeFormatter.ISO_LOCAL_DATE_TIME,
                DateTimeFormatter.ofPattern("yyyy/MM/dd HH:mm:ss"),
                DateTimeFormatter.ofPattern("yyyy/MM/dd HH:mm"),
                DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"),
                DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"),
                DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss"),
                DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm"),
                DateTimeFormatter.ofPattern("M/d/yyyy H:mm:ss"),
                DateTimeFormatter.ofPattern("M/d/yyyy H:mm")
        )) {
            try {
                return LocalDateTime.parse(text, formatter);
            } catch (Exception ignored) {
            }
        }

        LocalDate date = parseLocalDate(cell);
        return date != null ? date.atStartOfDay() : null;
    }

    private LocalDateTime resolveImportedConfirmation(Row row, Map<String, Integer> headers, String responsibleLeader, String importer) {
        String status = normalizePersonText(parseString(getCell(row, headers.getOrDefault("confirmationStatus", -1))));
        String confirmedBy = parseString(getCell(row, headers.getOrDefault("confirmedBy", -1)));
        Cell timeCell = getCell(row, headers.getOrDefault("confirmedAt", -1));
        String timeText = parseString(timeCell);
        boolean hasMetadata = (confirmedBy != null && !confirmedBy.isBlank()) || (timeText != null && !timeText.isBlank());
        boolean pending = status.startsWith("chua xac nhan") || status.startsWith("未確認") || status.equals("pending") || status.equals("false") || status.equals("0");
        boolean confirmed = status.startsWith("da xac nhan") || status.startsWith("đa xac nhan") || status.startsWith("已確認") || status.equals("confirmed") || status.equals("true") || status.equals("1");
        if (!status.isBlank() && !pending && !confirmed) {
            throw new IllegalArgumentException("Trạng thái xác nhận không hợp lệ tại dòng " + (row.getRowNum() + 1));
        }
        if (pending && hasMetadata) {
            throw new IllegalArgumentException("Báo cáo chưa xác nhận không được có người hoặc thời điểm xác nhận.");
        }
        if (!confirmed && !hasMetadata) return null;

        User leader = importer == null ? null : userRepository.findByUsername(importer).orElse(null);
        String responsible = normalizePersonText(responsibleLeader);
        if (leader == null || !leader.isActive() || leader.getRole() != Role.ROLE_LEADER || responsible.isBlank()
                || !(responsible.equals(normalizePersonText(leader.getUsername())) || responsible.equals(normalizePersonText(leader.getFullName())))) {
            throw new AccessDeniedException("Chỉ cán bộ phụ trách ROLE_LEADER được import báo cáo đã xác nhận.");
        }
        if (confirmedBy != null && !confirmedBy.isBlank() && !confirmedBy.trim().equals(leader.getUsername())) {
            throw new AccessDeniedException("Không thể import xác nhận thay cho tài khoản khác.");
        }
        LocalDateTime confirmedAt = timeText == null || timeText.isBlank() ? AppClock.now() : parseLocalDateTime(timeCell);
        if (confirmedAt == null || confirmedAt.isAfter(AppClock.now())) {
            throw new IllegalArgumentException("Thời điểm xác nhận không hợp lệ hoặc ở tương lai.");
        }
        return confirmedAt;
    }

    private LocalDateTime parseImportedCreatedAt(Row row, Map<String, Integer> headerIndex) {
        Cell createdAtCell = getCell(row, headerIndex.getOrDefault("createdAt", -1));
        LocalDate reportDate = parseLocalDate(getCell(row, headerIndex.getOrDefault("reportDate", -1)));
        if (createdAtCell != null
                && createdAtCell.getCellType() == CellType.NUMERIC
                && createdAtCell.getNumericCellValue() >= 0
                && createdAtCell.getNumericCellValue() < 1) {
            LocalTime time = parseLocalTime(createdAtCell);
            return time == null ? null : (reportDate != null ? reportDate : AppClock.today()).atTime(time);
        }

        LocalDateTime createdAt = parseLocalDateTime(createdAtCell);
        if (createdAt != null) {
            return createdAt;
        }

        LocalTime time = parseLocalTime(createdAtCell);
        if (time == null) {
            return null;
        }

        return (reportDate != null ? reportDate : AppClock.today()).atTime(time);
    }

    private LocalTime parseLocalTime(Cell cell) {
        if (cell == null) return null;
        if (cell.getCellType() == CellType.NUMERIC && org.apache.poi.ss.usermodel.DateUtil.isCellDateFormatted(cell)) {
            return cell.getLocalDateTimeCellValue().toLocalTime().withSecond(0).withNano(0);
        }
        String text = parseString(cell);
        if (text == null) return null;

        for (DateTimeFormatter formatter : List.of(
                DateTimeFormatter.ofPattern("HH:mm"),
                DateTimeFormatter.ofPattern("H:mm"),
                DateTimeFormatter.ofPattern("HH:mm:ss"),
                DateTimeFormatter.ofPattern("H:mm:ss")
        )) {
            try {
                return LocalTime.parse(text, formatter).withSecond(0).withNano(0);
            } catch (Exception ignored) {
            }
        }
        return null;
    }

    private BigDecimal parseBigDecimal(Cell cell) {
        if (cell == null) return null;
        if (cell.getCellType() == CellType.NUMERIC) {
            return BigDecimal.valueOf(cell.getNumericCellValue());
        }
        if (cell.getCellType() == CellType.FORMULA) {
            if (cell.getCachedFormulaResultType() == CellType.NUMERIC) {
                return BigDecimal.valueOf(cell.getNumericCellValue());
            }
            if (cell.getCachedFormulaResultType() == CellType.STRING) {
                String cachedText = cell.getStringCellValue();
                return parseBigDecimalText(cachedText);
            }
        }
        String text = parseString(cell);
        return parseBigDecimalText(text);
    }

    private BigDecimal parseBigDecimalText(String text) {
        if (text == null) return null;
        boolean percent = text.contains("%");
        try {
            BigDecimal value = new BigDecimal(text.replaceAll("[, %]", ""));
            return percent ? value.divide(BigDecimal.valueOf(100), 8, java.math.RoundingMode.HALF_UP) : value;
        } catch (Exception ignored) {
            return null;
        }
    }

    private BigDecimal parsePercentPoints(Cell cell) {
        if (cell == null) return null;
        String text = parseString(cell);
        if (text != null && text.contains("%")) {
            try {
                return new BigDecimal(text.replaceAll("[, %]", ""));
            } catch (Exception ignored) {
                return null;
            }
        }
        return parseBigDecimal(cell);
    }

    private Cell getCell(Row row, int index) {
        if (index < 0) return null;
        return row.getCell(index);
    }

    private Cell getMergedAwareCell(Sheet sheet, Row row, int index) {
        if (row == null || index < 0) {
            return null;
        }
        int rowIndex = row.getRowNum();
        for (CellRangeAddress region : sheet.getMergedRegions()) {
            if (region.isInRange(rowIndex, index)) {
                Row firstRow = sheet.getRow(region.getFirstRow());
                return firstRow == null ? null : firstRow.getCell(region.getFirstColumn());
            }
        }
        return row.getCell(index);
    }

    private Integer resolveImportedDowntimeMinutes(Row row, Map<String, Integer> headerIndex) {
        Integer downtime = parseInteger(getCell(row, headerIndex.getOrDefault("downtimeMinutes", -1)));
        if (downtime != null) {
            return downtime;
        }

        Integer rowMinutesTotal = parseIntegerTotal(getCell(row, headerIndex.getOrDefault("downtimeRowMinutes", -1)));
        if (rowMinutesTotal != null) {
            return rowMinutesTotal;
        }

        Integer shiftMinutes = parseInteger(getCell(row, headerIndex.getOrDefault("shiftStandardTimeMinutes", -1)));
        Integer operatingMinutes = parseInteger(getCell(row, headerIndex.getOrDefault("totalOperatingMinutes", -1)));
        if (shiftMinutes != null && operatingMinutes != null) {
            return Math.max(shiftMinutes - operatingMinutes, 0);
        }

        return null;
    }

    private Integer resolveImportedDefectQuantity(Row row, Map<String, Integer> headerIndex) {
        Integer defectQuantity = parseInteger(getCell(row, headerIndex.getOrDefault("defectQuantity", -1)));
        if (defectQuantity != null) {
            return defectQuantity;
        }
        Integer internalDefectQuantity = parseInteger(getCell(row, headerIndex.getOrDefault("internalDefectQuantity", -1)));
        Integer externalDefectQuantity = parseInteger(getCell(row, headerIndex.getOrDefault("externalDefectQuantity", -1)));
        if (internalDefectQuantity != null || externalDefectQuantity != null) {
            return Math.max(internalDefectQuantity != null ? internalDefectQuantity : 0, 0)
                    + Math.max(externalDefectQuantity != null ? externalDefectQuantity : 0, 0);
        }
        Integer inputQuantity = parseInteger(getCell(row, headerIndex.getOrDefault("inputQuantity", -1)));
        Integer goodQuantity = parseInteger(getCell(row, headerIndex.getOrDefault("goodQuantity", -1)));
        if (inputQuantity != null && goodQuantity != null) {
            return Math.max(inputQuantity - goodQuantity, 0);
        }
        return 0;
    }

    private Integer parseInteger(Cell cell) {
        if (cell == null) return null;
        if (cell.getCellType() == CellType.NUMERIC) {
            return (int) cell.getNumericCellValue();
        }
        if (cell.getCellType() == CellType.FORMULA) {
            if (cell.getCachedFormulaResultType() == CellType.NUMERIC) {
                return (int) cell.getNumericCellValue();
            }
            if (cell.getCachedFormulaResultType() == CellType.STRING) {
                return parseIntegerText(cell.getStringCellValue());
            }
        }
        String text = parseString(cell);
        return parseIntegerText(text);
    }

    private Integer parseIntegerText(String text) {
        if (text == null) return null;
        try {
            return Integer.parseInt(text.replaceAll("[, ]", ""));
        } catch (Exception ignored) {
            try {
                return (int) Double.parseDouble(text.replaceAll("[, ]", ""));
            } catch (Exception ex) {
                return null;
            }
        }
    }

    @Transactional(readOnly = true)
    public List<ProductionReportResponse> getReports(LocalDate from, LocalDate to, String lineCode, String shiftName, String partNumber, String operatorName) {
        LocalDate effectiveFrom = from != null ? from : AppClock.today();
        LocalDate effectiveTo = to != null ? to : effectiveFrom;
        List<DailyProductionReport> reports = reportRepository.findWithDetailsByReportDateBetweenOrderByReportDateDescCreatedAtDesc(effectiveFrom, effectiveTo);
        Map<String, String> operatorNames = loadOperatorNames(reports);
        String operatorTerm = operatorName != null ? operatorName.trim().toLowerCase(Locale.ROOT) : "";
        List<DailyProductionReport> filtered = reports.stream()
                .filter(r -> lineCode == null || lineCode.isBlank() || (r.getLine() != null && lineCode.equals(r.getLine().getLineCode())))
                .filter(r -> shiftName == null || shiftName.isBlank() || (r.getShift() != null && shiftName.equals(r.getShift().getShiftName())))
                .filter(r -> partNumber == null || partNumber.isBlank() || (r.getProduct() != null && r.getProduct().getPartNumber().contains(partNumber)))
                .filter(r -> operatorTerm.isBlank() || (r.getCreatedBy() != null
                        && (r.getCreatedBy().toLowerCase(Locale.ROOT).contains(operatorTerm)
                        || operatorNames.getOrDefault(r.getCreatedBy(), r.getCreatedBy()).toLowerCase(Locale.ROOT).contains(operatorTerm))))
                .sorted(Comparator.comparing(DailyProductionReport::getCreatedAt).reversed())
                .toList();
        if (filtered.isEmpty()) return List.of();
        ReportLookups lookups = loadReportLookups(filtered, operatorNames);
        return filtered.stream().map(report -> toResponse(report, null, lookups)).toList();
    }

    private Map<String, String> loadOperatorNames(List<DailyProductionReport> reports) {
        List<String> usernames = reports.stream().map(DailyProductionReport::getCreatedBy)
                .filter(name -> name != null && !name.isBlank()).distinct().toList();
        if (usernames.isEmpty()) return Map.of();
        Map<String, String> names = new HashMap<>();
        userRepository.findByUsernameIn(usernames).forEach(user -> names.put(user.getUsername(),
                user.getFullName() != null && !user.getFullName().isBlank() ? user.getFullName() : user.getUsername()));
        return names;
    }

    private ReportLookups loadReportLookups(List<DailyProductionReport> reports, Map<String, String> operatorNames) {
        List<Long> ids = reports.stream().map(DailyProductionReport::getId).toList();
        Map<Long, List<ProductionReportLotDto>> lots = reportLotRepository.findByReportIdInOrderByIdAsc(ids).stream()
                .collect(java.util.stream.Collectors.groupingBy(lot -> lot.getReport().getId(),
                        java.util.stream.Collectors.mapping(this::toLotDto, java.util.stream.Collectors.toList())));
        Map<Long, List<ProductionReportDowntimeDto>> downtimes = reportDowntimeRepository.findByReportIdInOrderByIdAsc(ids).stream()
                .collect(java.util.stream.Collectors.groupingBy(item -> item.getReport().getId(),
                        java.util.stream.Collectors.mapping(this::toDowntimeDto, java.util.stream.Collectors.toList())));
        List<Long> processIds = reports.stream().flatMap(report -> parseProcessIds(report.getProcessIds()).stream()).distinct().toList();
        Map<Long, BigDecimal> cycleTimes = new HashMap<>();
        if (!processIds.isEmpty()) {
            productProcessRepository.findAllById(processIds).stream()
                    .filter(process -> process.getCycleTimeSeconds() != null && process.getCycleTimeSeconds().signum() > 0)
                    .forEach(process -> cycleTimes.put(process.getId(), process.getCycleTimeSeconds()));
        }
        Map<String, Boolean> machines = new HashMap<>();
        reports.forEach(report -> machines.computeIfAbsent(report.getMachineCode(), formulaService::isNonElectricMachine));
        return new ReportLookups(lots, downtimes, operatorNames, cycleTimes, machines);
    }

    @Transactional(readOnly = true)
    public List<ProductionReportResponse> getMyReports(String createdBy, LocalDate reportDate, String lineCode, String shiftName, String partNumber) {
        User currentUser = userRepository.findByUsername(createdBy).orElse(null);
        List<DailyProductionReport> reports;
        if (currentUser == null || currentUser.getRole() == Role.ROLE_OPERATOR) {
            boolean hasLineFilter = lineCode != null && !lineCode.isBlank();
            if (reportDate == null) {
                reports = hasLineFilter
                        ? reportRepository.findByCreatedByAndLine_LineCodeOrderByCreatedAtDesc(createdBy, lineCode)
                        : reportRepository.findByCreatedByOrderByCreatedAtDesc(createdBy);
            } else {
                reports = hasLineFilter
                        ? reportRepository.findByCreatedByAndLine_LineCodeAndReportDateOrderByCreatedAtDesc(createdBy, lineCode, reportDate)
                        : reportRepository.findByCreatedByAndReportDateOrderByCreatedAtDesc(createdBy, reportDate);
            }
        } else {
            reports = reportDate == null
                    ? reportRepository.findAll()
                    : reportRepository.findByReportDateOrderByCreatedAtDesc(reportDate);
        }

        List<DailyProductionReport> filtered = reports.stream()
        .filter(r -> canAppearInMyReports(r, currentUser, createdBy))
        .filter(r -> lineCode == null || lineCode.isBlank()
            || (r.getLine() != null
            && lineCode.equals(r.getLine().getLineCode())))
        .filter(r -> shiftName == null || shiftName.isBlank()
            || (r.getShift() != null
            && shiftName.equals(r.getShift().getShiftName())))
        .filter(r -> partNumber == null || partNumber.isBlank()
            || (r.getProduct() != null
            && r.getProduct().getPartNumber().contains(partNumber)))
        .sorted(Comparator.comparing(
            DailyProductionReport::getCreatedAt).reversed())
        .toList();

    if (filtered.isEmpty()) {
        return List.of();
    }

    Map<String, String> operatorNames =
        loadOperatorNames(filtered);

    ReportLookups lookups =
        loadReportLookups(filtered, operatorNames);

    return filtered.stream()
        .map(r -> toResponse(r, null, lookups))
        .toList();
    }

    @Transactional(readOnly = true)
    public List<ProductionReportResponse> getTodayReports(LocalDate reportDate, String lineCode, String machineCode, String partNumber, String operatorName) {
        LocalDate date = reportDate != null ? reportDate : AppClock.today();
        List<DailyProductionReport> reports = (lineCode == null || lineCode.isBlank())
                ? reportRepository.findByReportDateOrderByCreatedAtDesc(date)
                : reportRepository.findByReportDateAndLine_LineCodeOrderByCreatedAtDesc(date, lineCode);
        String machineTerm = machineCode != null ? machineCode.trim().toLowerCase(Locale.ROOT) : "";
        String partTerm = partNumber != null ? partNumber.trim().toLowerCase(Locale.ROOT) : "";
        String operatorTerm = operatorName != null ? operatorName.trim().toLowerCase(Locale.ROOT) : "";
        return reports.stream()
                .filter(r -> machineTerm.isBlank() || (r.getMachineCode() != null && r.getMachineCode().toLowerCase(Locale.ROOT).contains(machineTerm)))
                .filter(r -> partTerm.isBlank() || (r.getProduct() != null && r.getProduct().getPartNumber() != null && r.getProduct().getPartNumber().toLowerCase(Locale.ROOT).contains(partTerm)))
                .filter(r -> operatorTerm.isBlank() || operatorMatches(r.getCreatedBy(), operatorTerm))
                .map(r -> toResponse(r, null))
                .toList();
    }

    @Transactional(readOnly = true)
    public DashboardSummaryResponse getDashboard(LocalDate reportDate, LocalDate from, LocalDate to, String lineCode) {
        LocalDate effectiveFrom = from != null ? from : (reportDate != null ? reportDate : AppClock.today());
        LocalDate effectiveTo = to != null ? to : effectiveFrom;
        List<DailyProductionReport> reports = reportRepository.findByReportDateBetweenOrderByReportDateDescCreatedAtDesc(effectiveFrom, effectiveTo);
        if (lineCode != null && !lineCode.isBlank()) {
            reports = reports.stream()
                    .filter(r -> r.getLine() != null && lineCode.equals(r.getLine().getLineCode()))
                    .toList();
        }

        Map<String, Boolean> nonElectricByCode = new HashMap<>();
        reports.forEach(report -> nonElectricByCode.computeIfAbsent(report.getMachineCode(), formulaService::isNonElectricMachine));
        java.util.function.Function<DailyProductionReport, BigDecimal> effectiveOee = report ->
                Boolean.TRUE.equals(nonElectricByCode.get(report.getMachineCode()))
                        ? formulaService.nonElectricOee(report.getPerformanceRate(), report.getQualityRate()) : report.getOee();
        java.util.function.Function<DailyProductionReport, BigDecimal> effectiveA = report ->
                Boolean.TRUE.equals(nonElectricByCode.get(report.getMachineCode())) ? null : report.getAvailabilityRate();
        BigDecimal avgA = average(reports.stream().map(effectiveA).toList());
        BigDecimal avgP = average(reports.stream().map(DailyProductionReport::getPerformanceRate).toList());
        BigDecimal avgQ = average(reports.stream().map(DailyProductionReport::getQualityRate).toList());

        Map<String, List<DailyProductionReport>> reportsByLine = new java.util.TreeMap<>();
        for (Line line : lineRepository.findAll()) {
            if (lineCode == null || lineCode.isBlank() || lineCode.equals(line.getLineCode())) {
                reportsByLine.put(line.getLineCode(), new ArrayList<>());
            }
        }
        reports.stream().filter(report -> report.getLine() != null).forEach(report ->
                reportsByLine.computeIfAbsent(report.getLine().getLineCode(), key -> new ArrayList<>()).add(report));

        PowerDashboardResponse overall = dashboardGroup(reportsByLine, report -> true, effectiveOee, effectiveA, false);
        PowerDashboardResponse electric = dashboardGroup(reportsByLine,
                report -> !Boolean.TRUE.equals(nonElectricByCode.get(report.getMachineCode())), effectiveOee, effectiveA, false);
        PowerDashboardResponse nonElectric = dashboardGroup(reportsByLine,
                report -> Boolean.TRUE.equals(nonElectricByCode.get(report.getMachineCode())), effectiveOee, effectiveA, true);

        return new DashboardSummaryResponse(
                effectiveFrom.equals(effectiveTo) ? effectiveFrom.toString() : effectiveFrom + " - " + effectiveTo,
                overall.averageOee(), avgA, avgP, avgQ, overall.activeLines(), overall.warningCount(), overall.lines(),
                electric, nonElectric);
    }

    private PowerDashboardResponse dashboardGroup(
            Map<String, List<DailyProductionReport>> reportsByLine,
            java.util.function.Predicate<DailyProductionReport> includes,
            java.util.function.Function<DailyProductionReport, BigDecimal> effectiveOee,
            java.util.function.Function<DailyProductionReport, BigDecimal> effectiveA,
            boolean nonElectric) {
        List<DailyProductionReport> reports = reportsByLine.values().stream().flatMap(List::stream).filter(includes).toList();
        List<LineDashboardResponse> lineCards = reportsByLine.entrySet().stream()
                .map(entry -> {
                    List<DailyProductionReport> lineReports = entry.getValue().stream().filter(includes).toList();
                    boolean hasProduction = lineReports.stream().anyMatch(report ->
                            report.getInputQuantity() != null && report.getInputQuantity() > 0);
                    if (!hasProduction) {
                        return new LineDashboardResponse(entry.getKey(), BigDecimal.ZERO, nonElectric ? null : BigDecimal.ZERO,
                                BigDecimal.ZERO, BigDecimal.ZERO, "Không gia công", false);
                    }
                    BigDecimal oee = average(lineReports.stream().map(effectiveOee).toList());
                    BigDecimal av = average(lineReports.stream().map(effectiveA).toList());
                    BigDecimal pr = average(lineReports.stream().map(DailyProductionReport::getPerformanceRate).toList());
                    BigDecimal qr = average(lineReports.stream().map(DailyProductionReport::getQualityRate).toList());
                    return new LineDashboardResponse(entry.getKey(), oee, av, pr, qr, status(oee), true);
                })
                .toList();
                  //BigDecimal avgOee = lineCards.isEmpty() ? BigDecimal.ZERO : average(lineCards.stream().map(LineDashboardResponse::oee).toList());
                BigDecimal avgOee = average(
                lineCards.stream()
                        .filter(LineDashboardResponse::hasProduction)
                        .map(LineDashboardResponse::oee)
                        .toList()
                );
        long activeLines = lineCards.stream().filter(LineDashboardResponse::hasProduction).count();
        long warningCount = lineCards.stream().filter(LineDashboardResponse::hasProduction)
                .map(LineDashboardResponse::oee)
                .filter(o -> o != null && o.compareTo(new BigDecimal("0.65")) < 0)
                .count();

        return new PowerDashboardResponse(
                avgOee,
                average(reports.stream().map(effectiveA).toList()),
                average(reports.stream().map(DailyProductionReport::getPerformanceRate).toList()),
                average(reports.stream().map(DailyProductionReport::getQualityRate).toList()),
                activeLines,
                warningCount,
                lineCards
        );
    }

    private void applyCalculatedFields(DailyProductionReport entity, ProductionCalculationResponse calculated) {
        entity.setTargetQuantity(calculated.dailyTargetQuantity());
        entity.setDailyTargetQuantity(calculated.dailyTargetDayQuantity());
        entity.setProductionEfficiency(calculated.productionEfficiency());
        entity.setDailyTargetEfficiency(calculated.dailyTargetEfficiency());
        entity.setAvailabilityRate(calculated.availabilityRate());
        entity.setPerformanceRate(calculated.performanceRate());
        entity.setQualityRate(calculated.qualityRate());
        entity.setOee(calculated.oee());
        entity.setResponsibility(calculated.responsibility());
        entity.setDeductionPercent(calculated.deductionPercent());
        entity.setEvaluationLabel(calculated.evaluationLabel());
    }

    private ProductionCalculationResponse mergeCalculated(ProductionCalculationResponse calculated, com.swico.swico.dto.ProductionCalculationRequest request) {
        if (request == null) return calculated;
        boolean hasOverrides = request.shiftStandardTimeMinutes() != null
                || request.dailyTargetQuantity() != null
                || request.productionEfficiency() != null
                || request.availabilityRate() != null
                || request.performanceRate() != null
                || request.qualityRate() != null
                || request.oee() != null
                || request.evaluationLabel() != null;
        if (!hasOverrides) return calculated;

        boolean nonElectric = formulaService.isNonElectricMachine(request.machineCode());
        BigDecimal performance = request.performanceRate() != null ? request.performanceRate() : calculated.performanceRate();
        BigDecimal quality = request.qualityRate() != null ? request.qualityRate() : calculated.qualityRate();
        BigDecimal oee = nonElectric ? formulaService.nonElectricOee(performance, quality)
                : request.oee() != null ? request.oee() : calculated.oee();

        return new ProductionCalculationResponse(
                request.reportDate() != null ? request.reportDate() : calculated.reportDate(),
                request.lineCode() != null ? request.lineCode() : calculated.lineCode(),
                request.shiftName() != null ? request.shiftName() : calculated.shiftName(),
                request.machineCode() != null ? request.machineCode() : calculated.machineCode(),
                request.partNumber() != null ? request.partNumber() : calculated.partNumber(),
                request.partName() != null ? request.partName() : calculated.partName(),
                request.cycleTimeSeconds() != null ? request.cycleTimeSeconds() : calculated.cycleTimeSeconds(),
                request.totalOperatingMinutes() != null ? request.totalOperatingMinutes() : calculated.totalOperatingMinutes(),
                request.downtimeMinutes() != null ? request.downtimeMinutes() : calculated.downtimeMinutes(),
                request.inputQuantity() != null ? request.inputQuantity() : calculated.inputQuantity(),
                request.goodQuantity() != null ? request.goodQuantity() : calculated.goodQuantity(),
                request.defectQuantity() != null ? request.defectQuantity() : calculated.defectQuantity(),
                request.shiftStandardTimeMinutes() != null ? request.shiftStandardTimeMinutes() : calculated.shiftStandardTimeMinutes(),
                request.dailyTargetQuantity() != null ? request.dailyTargetQuantity() : calculated.dailyTargetQuantity(),
                calculated.dailyTargetDayQuantity(),
                request.productionEfficiency() != null ? request.productionEfficiency() : calculated.productionEfficiency(),
                calculated.dailyTargetEfficiency(),
                nonElectric ? null : request.availabilityRate() != null ? request.availabilityRate() : calculated.availabilityRate(),
                request.performanceRate() != null ? request.performanceRate() : calculated.performanceRate(),
                request.qualityRate() != null ? request.qualityRate() : calculated.qualityRate(),
                oee,
                request.company() != null ? request.company() : calculated.company(),
                request.downtimeReason() != null ? request.downtimeReason() : calculated.downtimeReason(),
                calculated.responsibility(),
                calculated.deductionPercent(),
                nonElectric ? formulaService.evaluationLabel(oee) : request.evaluationLabel() != null ? request.evaluationLabel() : calculated.evaluationLabel()
        );
    }

    private ProductionReportResponse toResponse(DailyProductionReport report, ProductionCalculationResponse calculated) {
        return toResponse(report, calculated, null);
    }

    private ProductionReportResponse toResponse(DailyProductionReport report, ProductionCalculationResponse calculated, ReportLookups lookups) {
        boolean nonElectric = lookups == null ? formulaService.isNonElectricMachine(report.getMachineCode())
                : Boolean.TRUE.equals(lookups.nonElectricMachines().get(report.getMachineCode()));
        BigDecimal oee = nonElectric ? formulaService.nonElectricOee(report.getPerformanceRate(), report.getQualityRate()) : report.getOee();
        BigDecimal cycleTime = lookups == null ? resolveProcessCycleTime(parseProcessIds(report.getProcessIds()))
                : resolveProcessCycleTime(parseProcessIds(report.getProcessIds()), lookups.cycleTimes());
        if (cycleTime == null) {
            cycleTime = report.getProduct() != null ? report.getProduct().getCycleTimeSeconds() : null;
        }
        Integer shiftMinutes = report.getShift() != null ? report.getShift().getStandardTimeMinutes() : null;
        return new ProductionReportResponse(
                report.getId(),
                report.getReportDate() != null ? report.getReportDate().toString() : null,
                report.getLine() != null ? report.getLine().getLineCode() : null,
                report.getShift() != null ? report.getShift().getShiftName() : null,
                report.getMachineCode(),
                report.getProduct() != null ? report.getProduct().getPartNumber() : null,
                report.getProduct() != null ? report.getProduct().getPartName() : null,
                cycleTime,
                report.getTotalOperatingMinutes(),
                report.getDowntimeMinutes(),
                report.getInputQuantity(),
                report.getGoodQuantity(),
                report.getDefectQuantity(),
                report.getInternalDefectQuantity(),
                report.getExternalDefectQuantity(),
                calculated != null ? calculated.company() : report.getCompany(),
                report.getLotNo(),
                lookups == null ? operatorDisplayName(report.getCreatedBy())
                        : report.getCreatedBy() == null ? null : lookups.operatorNames().getOrDefault(report.getCreatedBy(), report.getCreatedBy()),
                report.getResponsibleLeader(),
                normalizeEmploymentStatus(report.getEmploymentStatus()),
                calculated != null ? calculated.downtimeReason() : report.getDowntimeReason(),
                calculated != null ? calculated.responsibility() : report.getResponsibility(),
                calculated != null ? calculated.deductionPercent() : report.getDeductionPercent(),
                parseProcessIds(report.getProcessIds()),
                shiftMinutes,
                calculated != null ? calculated.dailyTargetQuantity() : report.getTargetQuantity(),
                calculated != null ? calculated.dailyTargetDayQuantity() : report.getDailyTargetQuantity(),
                calculated != null ? calculated.productionEfficiency() : report.getProductionEfficiency(),
                calculated != null ? calculated.dailyTargetEfficiency() : report.getDailyTargetEfficiency(),
                nonElectric ? null : report.getAvailabilityRate(),
                report.getPerformanceRate(),
                report.getQualityRate(),
                oee,
                nonElectric ? formulaService.evaluationLabel(oee) : calculated != null ? calculated.evaluationLabel() : report.getEvaluationLabel(),
                report.getCreatedAt(),
                report.getUpdatedAt(),
                report.getCreatedBy(),
                lookups == null ? reportLots(report) : lookups.lots().getOrDefault(report.getId(), fallbackLotRows(report)),
                lookups == null ? reportDowntimes(report) : lookups.downtimes().getOrDefault(report.getId(), fallbackDowntimeRows(report.getDowntimeReason(), report.getDowntimeMinutes())),
                report.getConfirmedBy(),
                report.getConfirmedAt()
        );
    }

    private List<ProductionReportLotDto> reportLots(DailyProductionReport report) {
        if (report.getId() == null) {
            return java.util.Collections.emptyList();
        }
        List<ProductionReportLotDto> lots = reportLotRepository.findByReportIdOrderByIdAsc(report.getId()).stream()
                .map(this::toLotDto)
                .toList();
        return lots.isEmpty() ? fallbackLotRows(report) : lots;
    }

    private ProductionReportLotDto toLotDto(DailyProductionReportLot lot) {
        return new ProductionReportLotDto(
                lot.getId(),
                lot.getLotNo(),
                lot.getInputQuantity(),
                lot.getGoodQuantity(),
                lot.getDefectQuantity(),
                lot.getInternalDefectQuantity(),
                lot.getExternalDefectQuantity()
        );
    }

    private List<ProductionReportDowntimeDto> reportDowntimes(DailyProductionReport report) {
        if (report.getId() == null) {
            return java.util.Collections.emptyList();
        }
        List<ProductionReportDowntimeDto> downtimes = reportDowntimeRepository.findByReportIdOrderByIdAsc(report.getId()).stream()
                .map(this::toDowntimeDto)
                .toList();
        return downtimes.isEmpty() ? fallbackDowntimeRows(report.getDowntimeReason(), report.getDowntimeMinutes()) : downtimes;
    }

    private ProductionReportDowntimeDto toDowntimeDto(DailyProductionReportDowntime downtime) {
        return new ProductionReportDowntimeDto(
                downtime.getId(),
                downtime.getReasonCategoryCode(),
                downtime.getReason(),
                downtime.getMinutes(),
                downtime.getLotNo()
        );
    }

    private String operatorDisplayName(String username) {
        if (username == null || username.isBlank()) {
            return null;
        }
        return userRepository.findByUsername(username)
                .map(user -> user.getFullName() != null && !user.getFullName().isBlank() ? user.getFullName() : user.getUsername())
                .orElse(username);
    }

    private String normalizeEmploymentStatus(String value) {
        if (value == null || value.isBlank()) {
            return "NORMAL";
        }
        String normalized = value.trim().toUpperCase(Locale.ROOT);
        String folded = normalizePersonText(value);
        return "TRAINEE".equals(normalized) || folded.contains("hoc viec") || value.contains("學徒") || value.contains("学徒")
                ? "TRAINEE"
                : "NORMAL";
    }

    private boolean operatorMatches(String username, String operatorTerm) {
        if (username == null || username.isBlank()) {
            return false;
        }
        String normalizedUsername = username.toLowerCase(Locale.ROOT);
        if (normalizedUsername.contains(operatorTerm)) {
            return true;
        }
        String displayName = operatorDisplayName(username);
        return displayName != null && displayName.toLowerCase(Locale.ROOT).contains(operatorTerm);
    }

    private void assertCanModifyReport(DailyProductionReport report, String username) {
        User currentUser = username == null ? null : userRepository.findByUsername(username).orElse(null);
        if (report.getConfirmedAt() != null && (currentUser == null || currentUser.getRole() != Role.ROLE_ADMIN)) {
            throw new AccessDeniedException("Báo cáo đã được cán bộ phụ trách xác nhận và khóa.");
        }
        if (!canModifyReport(report, currentUser, username)) {
            throw new AccessDeniedException("Bạn không có quyền sửa hoặc xóa báo cáo này.");
        }
    }

    private boolean canAppearInMyReports(DailyProductionReport report, User currentUser, String username) {
        if (currentUser == null) {
            return sameText(report.getCreatedBy(), username);
        }
        if (currentUser.getRole() == Role.ROLE_ADMIN) {
            return true;
        }
        if (currentUser.getRole() == Role.ROLE_LEADER || currentUser.getRole() == Role.ROLE_MANAGER) {
            return isOwnReport(report, currentUser.getUsername()) || leaderMatchesReport(report, currentUser);
        }
        return isOwnReport(report, currentUser.getUsername());
    }

    private boolean canModifyReport(DailyProductionReport report, User currentUser, String username) {
        if (currentUser == null) {
            return false;
        }
        if (currentUser.getRole() == Role.ROLE_ADMIN) {
            return true;
        }
        if (report.getConfirmedAt() != null) {
            return false;
        }
        if (currentUser.getRole() == Role.ROLE_LEADER || currentUser.getRole() == Role.ROLE_MANAGER) {
            return (isOwnReport(report, currentUser.getUsername()) || leaderMatchesReport(report, currentUser))
                    && withinCreatedDays(report, 3);
        }
        return isOwnReport(report, currentUser.getUsername()) && withinCreatedDays(report, 1);
    }

    private boolean isOwnReport(DailyProductionReport report, String username) {
        return sameText(report.getCreatedBy(), username);
    }

    private boolean leaderMatchesReport(DailyProductionReport report, User leader) {
        String responsibleLeader = normalizePersonText(report.getResponsibleLeader());
        if (responsibleLeader.isBlank()) {
            return false;
        }
        String username = normalizePersonText(leader.getUsername());
        String fullName = normalizePersonText(leader.getFullName());
        return responsibleLeader.equals(username)
                || responsibleLeader.equals(fullName)
                || (!username.isBlank() && responsibleLeader.contains(username))
                || (!fullName.isBlank() && responsibleLeader.contains(fullName));
    }

    private boolean withinCreatedDays(DailyProductionReport report, long days) {
        if (report.getCreatedAt() != null) {
            return !report.getCreatedAt().isBefore(AppClock.now().minusDays(days));
        }
        if (report.getReportDate() != null) {
            return !report.getReportDate().isBefore(AppClock.today().minusDays(days));
        }
        return false;
    }

    private boolean sameText(String left, String right) {
        return normalizePersonText(left).equals(normalizePersonText(right));
    }

    private String normalizePersonText(String value) {
        if (value == null) {
            return "";
        }
        return Normalizer.normalize(value.trim().toLowerCase(Locale.ROOT), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .replaceAll("\\s+", " ");
    }

    private BigDecimal average(List<BigDecimal> values) {
        List<BigDecimal> filtered = values.stream().filter(v -> v != null).toList();
        if (filtered.isEmpty()) {
            return null;
        }
        BigDecimal sum = filtered.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        return sum.divide(BigDecimal.valueOf(filtered.size()), 4, java.math.RoundingMode.HALF_UP);
    }

    private String status(BigDecimal oee) {
        if (oee == null) {
            return "N/A";
        }
        if (oee.compareTo(new BigDecimal("0.85")) >= 0) {
            return "Ổn định";
        }
        if (oee.compareTo(new BigDecimal("0.65")) >= 0) {
            return "Theo dõi";
        }
        return "Cảnh báo";
    }
}
