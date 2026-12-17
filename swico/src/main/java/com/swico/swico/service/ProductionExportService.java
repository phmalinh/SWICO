package com.swico.swico.service;

import com.swico.swico.dto.ProductionCalculationRequest;
import com.swico.swico.dto.ProductionCalculationResponse;
import com.swico.swico.dto.ProductionReportDowntimeDto;
import com.swico.swico.dto.ProductionReportLotDto;
import com.swico.swico.dto.ProductionReportResponse;
import com.swico.swico.dto.PivotExportRequest;
import com.swico.swico.dto.PivotDetailExportRequest;
import org.apache.poi.xssf.usermodel.XSSFCellStyle;
import org.apache.poi.xssf.usermodel.XSSFColor;
import com.swico.swico.entity.ProductProcess;
import com.swico.swico.repository.ProductProcessRepository;
import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.DataFormat;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.HorizontalAlignment;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.VerticalAlignment;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.ss.util.CellReference;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Service
public class ProductionExportService {

    private record ExportDetailLine(ProductionReportLotDto lot, ProductionReportDowntimeDto downtime) {}

    private final ProductProcessRepository productProcessRepository;
    private final ProductionFormulaService formulaService;

    public ProductionExportService(ProductProcessRepository productProcessRepository, ProductionFormulaService formulaService) {
        this.productProcessRepository = productProcessRepository;
        this.formulaService = formulaService;
    }

    public byte[] exportPivotDetail(PivotDetailExportRequest request) {
        try (Workbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            writeDetailTable(workbook, request.sheetName(), request.headers(), request.rows().stream()
                    .map(item -> java.util.Arrays.<Object>asList(item.partNumber(), item.processCode(), item.workDate(),
                            item.inputQuantity(), item.goodQuantity(), item.internalDefectQuantity(), item.externalDefectQuantity()))
                    .toList(), false);
            if (request.employees() != null) {
                var employees = request.employees();
                writeDetailTable(workbook, employees.sheetName(), employees.headers(), employees.rows().stream()
                        .map(item -> java.util.Arrays.<Object>asList(item.responsibleLeader(), item.operatorName(), item.workDate(),
                                item.productionEfficiency(), item.availabilityRate(), item.performanceRate(), item.qualityRate(), item.oee()))
                        .toList(), true);
            }
            workbook.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("Failed to generate detailed pivot Excel export", e);
        }
    }

    private void writeDetailTable(Workbook workbook, String name, List<String> headers, List<List<Object>> rows, boolean rates) {
        Sheet sheet = workbook.createSheet(name);
        sheet.setDisplayGridlines(false);
        CellStyle headerStyle = createHeaderStyle(workbook);
        ((XSSFCellStyle) headerStyle).setFillForegroundColor(new XSSFColor(new byte[]{31, 78, 121}, null));
        Row header = sheet.createRow(0);
        header.setHeightInPoints(36);
        int[] widths = rates ? new int[]{32, 32, 20, 26, 24, 24, 24, 22} : new int[]{20, 18, 20, 28, 24, 24, 26};
        for (int col = 0; col < widths.length; col++) {
            setValue(header.createCell(col), headers.get(col), headerStyle);
            sheet.setColumnWidth(col, widths[col] * 256);
        }
        CellStyle[][] styles = new CellStyle[2][3];
        for (int stripe = 0; stripe < 2; stripe++) {
            for (int kind = 0; kind < 3; kind++) {
                CellStyle style = workbook.createCellStyle();
                style.setAlignment(kind == 2 ? HorizontalAlignment.RIGHT : rates && kind == 0 ? HorizontalAlignment.LEFT : HorizontalAlignment.CENTER);
                style.setVerticalAlignment(VerticalAlignment.CENTER);
                style.setWrapText(rates && kind == 0);
                style.setBorderBottom(BorderStyle.THIN);
                style.setBorderRight(BorderStyle.THIN);
                style.setBottomBorderColor(IndexedColors.GREY_25_PERCENT.getIndex());
                style.setRightBorderColor(IndexedColors.GREY_25_PERCENT.getIndex());
                style.setDataFormat(workbook.createDataFormat().getFormat(kind == 0 ? "@" : kind == 1 ? "yyyy-mm-dd" : rates ? "0.00%" : "#,##0"));
                if (stripe == 1) {
                    ((XSSFCellStyle) style).setFillForegroundColor(new XSSFColor(new byte[]{(byte) 242, (byte) 245, (byte) 247}, null));
                    style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
                }
                styles[stripe][kind] = style;
            }
        }
        int rowIndex = 1;
        for (List<Object> values : rows) {
            Row row = sheet.createRow(rowIndex);
            row.setHeightInPoints(rates ? 30 : 20);
            CellStyle[] rowStyles = styles[(rowIndex - 1) % 2];
            for (int col = 0; col < values.size(); col++) {
                Cell cell = row.createCell(col);
                Object value = values.get(col);
                if (value instanceof String text) cell.setCellValue(text);
                else if (value instanceof LocalDate date) cell.setCellValue(date);
                else if (value instanceof Number number) cell.setCellValue(number.doubleValue());
                cell.setCellStyle(rowStyles[col < 2 ? 0 : col == 2 ? 1 : 2]);
            }
            rowIndex++;
        }
        sheet.createFreezePane(3, 1);
        sheet.setAutoFilter(new CellRangeAddress(0, rowIndex - 1, 0, headers.size() - 1));
        sheet.getPrintSetup().setLandscape(true);
        sheet.getPrintSetup().setFitWidth((short) 1);
        sheet.getPrintSetup().setFitHeight((short) 0);
        sheet.setFitToPage(true);
        sheet.setRepeatingRows(new CellRangeAddress(0, 0, -1, -1));
    }

    public byte[] exportPivot(PivotExportRequest request) {
        try (Workbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            writePivotSheet(workbook, request.quantity(), false);
            writePivotSheet(workbook, request.rates(), true);
            workbook.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("Failed to generate pivot Excel export", e);
        }
    }

    private void writePivotSheet(Workbook workbook, PivotExportRequest.PivotSheet data, boolean rates) {
        Sheet sheet = workbook.createSheet(data.name());
        sheet.setRowSumsBelow(false);
        sheet.setDisplayGridlines(false);
        Font bold = workbook.createFont();
        bold.setFontName("Calibri");
        bold.setFontHeightInPoints((short) 11);
        bold.setBold(true);
        CellStyle headerStyle = workbook.createCellStyle();
        headerStyle.setFont(bold);
        headerStyle.setFillForegroundColor(IndexedColors.PALE_BLUE.getIndex());
        headerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        headerStyle.setAlignment(HorizontalAlignment.LEFT);
        CellStyle numberStyle = workbook.createCellStyle();
        numberStyle.setAlignment(HorizontalAlignment.RIGHT);
        numberStyle.setDataFormat(workbook.createDataFormat().getFormat(rates ? "0.00%" : "#,##0"));
        CellStyle groupNumberStyle = workbook.createCellStyle();
        groupNumberStyle.cloneStyleFrom(numberStyle);
        groupNumberStyle.setFont(bold);
        CellStyle[] labels = new CellStyle[3];
        for (int level = 0; level < labels.length; level++) {
            labels[level] = workbook.createCellStyle();
            labels[level].setIndention((short) level);
            if (level < 2) {
                labels[level].setFont(bold);
            }
        }
        CellStyle totalLabel = workbook.createCellStyle();
        CellStyle totalNumber = workbook.createCellStyle();
        totalNumber.cloneStyleFrom(numberStyle);
        for (CellStyle style : List.of(totalLabel, totalNumber)) {
            style.setFont(bold);
            style.setFillForegroundColor(IndexedColors.PALE_BLUE.getIndex());
            style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        }
        Row header = sheet.createRow(0);
        header.setHeightInPoints(20);
        for (int col = 0; col < data.headers().size(); col++) {
            setValue(header.createCell(col), data.headers().get(col), headerStyle);
            sheet.setColumnWidth(col, (col == 0 ? 45 : 24) * 256);
        }
        int rowIndex = 1;
        for (PivotExportRequest.PivotRow item : data.rows()) {
            if (item.values().size() != data.headers().size() - 1) {
                throw new IllegalArgumentException("Pivot row does not match column count");
            }
            Row row = sheet.createRow(rowIndex++);
            row.setHeightInPoints(16);
            setValue(row.createCell(0), item.label(), item.total() ? totalLabel : labels[item.level()]);
            for (int col = 0; col < item.values().size(); col++) {
                setValue(row.createCell(col + 1), item.values().get(col), item.total() ? totalNumber
                        : item.level() < 2 ? groupNumberStyle : numberStyle);
            }
        }
        for (int index = 0; index < data.rows().size(); index++) {
            PivotExportRequest.PivotRow parent = data.rows().get(index);
            if (parent.total() || parent.level() >= 2) {
                continue;
            }
            int end = index + 1;
            while (end < data.rows().size() && !data.rows().get(end).total()
                    && data.rows().get(end).level() > parent.level()) {
                end++;
            }
            if (end > index + 1) {
                sheet.groupRow(index + 2, end);
            }
        }
        sheet.createFreezePane(1, 1);
    }

    public byte[] exportV9(List<ProductionReportResponse> reports) {
        try (Workbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("\u6bcf\u65e5\u586b\u5beb V9");
            sheet.setDefaultColumnWidth(16);

            CellStyle headerStyle = createHeaderStyle(workbook);
            CellStyle textStyle = createTextStyle(workbook);
            CellStyle wrappedTextStyle = createWrappedTextStyle(workbook);
            CellStyle multilineStyle = createMultilineStyle(workbook);
            CellStyle decimalStyle = createDecimalStyle(workbook);
            CellStyle percentStyle = createPercentStyle(workbook);
            CellStyle intStyle = createIntStyle(workbook);
            CellStyle dateStyle = createDateStyle(workbook);
            CellStyle timeStyle = createTimeStyle(workbook);
            CellStyle confirmationTimeStyle = createTextStyle(workbook);
            confirmationTimeStyle.setDataFormat(workbook.createDataFormat().getFormat("dd/mm/yyyy hh:mm:ss"));

            String[] headers = {
                    "\u8f38\u5165\u6642\u9593\nGiờ nhập",
                    "\u65e5\u671f\nNgày", "\u7dda\u5225\nChuyền", "\u73ed\u5225\nCa (Dropdown)", "\u6a5f\u53f0\nMã Máy", "\u5ba2\u6236\nKhách hàng",
                    "\u4f5c\u54e1\nNhân Viên Thao Tác", "\u5de5\u4f5c\u72c0\u614b\nTrạng thái làm việc", "\u8ca0\u8cac\u5e79\u90e8\nCán Bộ Phụ Trách", "\u6599\u865f\nMã Hàng",
                    "\u54c1\u540d\nTên Hàng", "\u5de5\u5e8f\nCông Đoạn", "C/T (\u79d2)", "\u7e3d\u52d5\u6642\u9593(\u5206)\nTổng TG", "\u505c\u6a5f(\u5206)\nTG Dừng",
                    "\u505c\u6a5f\u539f\u56e0\nLý Do Dừng", "\u505c\u6a5f\u6642\u9593\nThời Gian", "\u6a19\u6e96\u5de5\u6642(\u5206)\nTG Ca", "\u6bcf\u65e5\u76ee\u6a19\nMục tiêu ngày", "\u5be6\u969b\u76ee\u6a19\nMục Tiêu", "\u6295\u5165\u6578\nSL Nhập",
                    "\u826f\u54c1\u6578\nSL Đạt", "\u4e0d\u826f\u6578\nSL Lỗi",
                    "\u4e0d\u826f\u6578\nSL Lỗi\n(\u5167\u88fd)", "\u4e0d\u826f\u6578\nSL Lỗi\n(\u5916\u88fd)", "Lotno",
                    "\u8cac\u4efb\nTrách Nhiệm", "\u6263\u9ede\u6578\n% Trừ", "\u751f\u7522\u6548\u7387\nHiệu Suất", "\u6bcf\u65e5\u76ee\u6a19\u6548\u7387\nHiệu suất mục tiêu ngày", "\u7a3c\u52d5\u7387 A", "\u6027\u80fd\u7387 P", "\u826f\u54c1\u7387 Q", "OEE", "\u8a55\u50f9\nĐánh Giá",
                    "確認狀態\nTrạng thái xác nhận", "確認時間\nThời điểm xác nhận"
            };

            Row header = sheet.createRow(0);
            header.setHeightInPoints(42);
            for (int i = 0; i < headers.length; i++) {
                Cell cell = header.createCell(i);
                cell.setCellValue(headers[i]);
                cell.setCellStyle(headerStyle);
            }

            int rowIndex = 1;
            Map<Long, String> processNames = exportProcessNames(reports);
            Map<String, Boolean> nonElectricMachines = new java.util.HashMap<>();
            for (ProductionReportResponse report : reports) {
                List<ProductionReportDowntimeDto> downtimes = effectiveDowntimes(report);
                List<ProductionReportLotDto> lots = effectiveLots(report);
                List<ExportDetailLine> detailLines = exportDetailLines(lots, downtimes);
                int reportLineCount = Math.max(detailLines.size(), 1);
                int firstRowIndex = rowIndex;
                Row row = sheet.createRow(rowIndex++);
                row.setHeightInPoints(22);
                for (int i = 1; i < reportLineCount; i++) {
                    Row detailRow = sheet.createRow(rowIndex++);
                    detailRow.setHeightInPoints(22);
                }

                setValue(row.createCell(0), report.createdAt(), timeStyle);
                setValue(row.createCell(1), report.reportDate(), dateStyle);
                setValue(row.createCell(2), report.lineCode(), textStyle);
                setValue(row.createCell(3), report.shiftName(), textStyle);
                setValue(row.createCell(4), report.machineCode(), textStyle);
                setValue(row.createCell(5), report.company(), textStyle);
                setValue(row.createCell(6), report.operatorName(), textStyle);
                setValue(row.createCell(7), employmentStatusLabel(report.employmentStatus()), textStyle);
                setValue(row.createCell(8), report.responsibleLeader(), textStyle);
                setValue(row.createCell(9), report.partNumber(), textStyle);
                setValue(row.createCell(10), report.partName(), textStyle);
                setValue(row.createCell(11), formatProcesses(report.processIds(), processNames), wrappedTextStyle);
                setValue(row.createCell(12), report.cycleTimeSeconds(), decimalStyle);
                setValue(row.createCell(13), report.totalOperatingMinutes(), intStyle);
                setValue(row.createCell(14), report.downtimeMinutes(), intStyle);
                writeDowntimeRows(sheet, firstRowIndex, reportLineCount, detailLines, multilineStyle, intStyle);
                setValue(row.createCell(17), report.shiftStandardTimeMinutes(), intStyle);
                setFormula(row.createCell(18), dailyTargetFormula(row), intStyle);
                setValue(row.createCell(19), floorQuantity(report.dailyTargetQuantity()), intStyle);
                writeLotRows(sheet, firstRowIndex, reportLineCount, detailLines, intStyle, multilineStyle);
                ProductionCalculationResponse fallback = null;
                if (report.responsibility() == null
                        || report.deductionPercent() == null
                        || report.productionEfficiency() == null
                        || (report.availabilityRate() == null
                        && !nonElectricMachines.computeIfAbsent(report.machineCode(), formulaService::isNonElectricMachine))) {
                    fallback = calculateFallback(report);
                }
                setValue(row.createCell(26), firstNonNull(report.responsibility(), fallback != null ? fallback.responsibility() : null), percentStyle);
                setValue(row.createCell(27), firstNonNull(report.deductionPercent(), fallback != null ? fallback.deductionPercent() : null), percentStyle);
                setValue(row.createCell(28), firstNonNull(report.productionEfficiency(), fallback != null ? fallback.productionEfficiency() : null), percentStyle);
                setFormula(row.createCell(29), dailyTargetEfficiencyFormula(row, rowIndex - 1), percentStyle);
                setValue(row.createCell(30), firstNonNull(report.availabilityRate(), fallback != null ? fallback.availabilityRate() : null), percentStyle);
                setValue(row.createCell(31), report.performanceRate(), percentStyle);
                setValue(row.createCell(32), report.qualityRate(), percentStyle);
                setValue(row.createCell(33), report.oee(), percentStyle);
                setValue(row.createCell(34), report.evaluationLabel(), textStyle);
                setValue(row.createCell(35), report.confirmedAt() == null ? "Chưa xác nhận / 未確認" : "Đã xác nhận / 已確認", textStyle);
                Cell confirmedAtCell = row.createCell(36);
                if (report.confirmedAt() != null) confirmedAtCell.setCellValue(report.confirmedAt());
                confirmedAtCell.setCellStyle(confirmationTimeStyle);
                mergeReportRows(sheet, firstRowIndex, rowIndex - 1, headers.length);
            }

            setReportColumnWidths(sheet);

            workbook.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("Failed to generate V9 Excel export", e);
        }
    }

    private String dailyTargetFormula(Row row) {
        int rowNumber = row.getRowNum() + 1;
        return "ROUNDDOWN(" + cellRef(rowNumber, 17) + "*60/" + cellRef(rowNumber, 12) + ",0)";
    }

    private void writeDowntimeRows(
            Sheet sheet,
            int firstRowIndex,
            int lineCount,
            List<ExportDetailLine> detailLines,
            CellStyle reasonStyle,
            CellStyle minutesStyle
    ) {
        for (int i = 0; i < lineCount; i++) {
            Row row = sheet.getRow(firstRowIndex + i);
            ProductionReportDowntimeDto downtime = i < detailLines.size() ? detailLines.get(i).downtime() : null;
            setValue(row.createCell(15), downtimeReasonText(downtime), reasonStyle);
            setValue(row.createCell(16), downtimeMinutesValue(downtime), minutesStyle);
        }
    }

    private void writeLotRows(
            Sheet sheet,
            int firstRowIndex,
            int lineCount,
            List<ExportDetailLine> detailLines,
            CellStyle intStyle,
            CellStyle textStyle
    ) {
        int index = 0;
        while (index < lineCount) {
            Row row = sheet.getRow(firstRowIndex + index);
            ProductionReportLotDto lot = lotAt(detailLines, index);
            writeLotCells(row, lot, intStyle, textStyle);

            int groupEnd = index;
            while (lot != null && groupEnd + 1 < lineCount && sameLot(lot, lotAt(detailLines, groupEnd + 1))) {
                groupEnd++;
            }
            if (groupEnd > index) {
                mergeLotRows(sheet, firstRowIndex + index, firstRowIndex + groupEnd);
            }
            index = groupEnd + 1;
        }
    }

    private ProductionReportLotDto lotAt(List<ExportDetailLine> detailLines, int index) {
        return index < detailLines.size() ? detailLines.get(index).lot() : null;
    }

    private void writeLotCells(Row row, ProductionReportLotDto lot, CellStyle intStyle, CellStyle textStyle) {
        setValue(row.createCell(20), lot != null ? lot.inputQuantity() : null, intStyle);
        setValue(row.createCell(21), lot != null ? lot.goodQuantity() : null, intStyle);
        setValue(row.createCell(22), lot != null ? lotDefectQuantity(lot) : null, intStyle);
        setValue(row.createCell(23), lot != null ? lot.internalDefectQuantity() : null, intStyle);
        setValue(row.createCell(24), lot != null ? lot.externalDefectQuantity() : null, intStyle);
        setValue(row.createCell(25), lotNoText(lot), textStyle);
    }

    private void mergeLotRows(Sheet sheet, int firstRowIndex, int lastRowIndex) {
        for (int col = 20; col <= 25; col++) {
            CellRangeAddress region = new CellRangeAddress(firstRowIndex, lastRowIndex, col, col);
            // Export rows and columns are generated in disjoint blocks.
            sheet.addMergedRegionUnsafe(region);
            applyBlackBorders(region, sheet);
        }
    }

    private boolean sameLot(ProductionReportLotDto left, ProductionReportLotDto right) {
        if (left == null || right == null) {
            return false;
        }
        return sameLotNo(left.lotNo(), right.lotNo())
                && Objects.equals(left.inputQuantity(), right.inputQuantity())
                && Objects.equals(left.goodQuantity(), right.goodQuantity())
                && Objects.equals(lotDefectQuantity(left), lotDefectQuantity(right))
                && Objects.equals(left.internalDefectQuantity(), right.internalDefectQuantity())
                && Objects.equals(left.externalDefectQuantity(), right.externalDefectQuantity());
    }

    private String downtimeReasonText(ProductionReportDowntimeDto downtime) {
        if (downtime == null || downtime.reason() == null || downtime.reason().isBlank()) {
            return "-";
        }
        return downtime.reason();
    }

    private Integer downtimeMinutesValue(ProductionReportDowntimeDto downtime) {
        if (downtime == null || downtime.minutes() == null) {
            return null;
        }
        return downtime.minutes();
    }

    private void mergeReportRows(Sheet sheet, int firstRowIndex, int lastRowIndex, int columnCount) {
        if (lastRowIndex <= firstRowIndex) {
            return;
        }
        for (int col = 0; col < columnCount; col++) {
            if (col == 15 || col == 16 || (col >= 20 && col <= 25)) {
                continue;
            }
            CellRangeAddress region = new CellRangeAddress(firstRowIndex, lastRowIndex, col, col);
            sheet.addMergedRegionUnsafe(region);
            applyBlackBorders(region, sheet);
        }
    }

    private void applyBlackBorders(CellRangeAddress region, Sheet sheet) {
        CellStyle style = sheet.getRow(region.getFirstRow()).getCell(region.getFirstColumn()).getCellStyle();
        for (int row = region.getFirstRow(); row <= region.getLastRow(); row++) {
            sheet.getRow(row).getCell(region.getFirstColumn(), Row.MissingCellPolicy.CREATE_NULL_AS_BLANK).setCellStyle(style);
        }
    }

    private void setReportColumnWidths(Sheet sheet) {
        int[] widths = {12, 14, 10, 32, 16, 22, 28, 22, 28, 22, 40, 22, 14, 16, 16,
                60, 16, 16, 18, 16, 16, 16, 16, 16, 16, 22, 18, 16, 18, 22, 16, 16, 16, 16, 28, 28, 26};
        for (int col = 0; col < widths.length; col++) {
            sheet.setColumnWidth(col, widths[col] * 256);
        }
    }

    private String lotNoText(ProductionReportLotDto lot) {
        if (lot == null) {
            return null;
        }
        return lot.lotNo() == null || lot.lotNo().isBlank() ? "-" : lot.lotNo();
    }

    private List<ExportDetailLine> exportDetailLines(List<ProductionReportLotDto> lots, List<ProductionReportDowntimeDto> downtimes) {
        boolean hasDowntimeLotNo = downtimes.stream().anyMatch(item -> item.lotNo() != null && !item.lotNo().isBlank());
        if (!hasDowntimeLotNo) {
            int lineCount = Math.max(Math.max(lots.size(), downtimes.size()), 1);
            return java.util.stream.IntStream.range(0, lineCount)
                    .mapToObj(index -> new ExportDetailLine(
                            index < lots.size() ? lots.get(index) : null,
                            index < downtimes.size() ? downtimes.get(index) : null
                    ))
                    .toList();
        }

        List<ExportDetailLine> lines = new java.util.ArrayList<>();
        for (ProductionReportLotDto lot : lots) {
            List<ProductionReportDowntimeDto> lotDowntimes = downtimes.stream()
                    .filter(downtime -> sameLotNo(downtime.lotNo(), lot.lotNo()))
                    .toList();
            if (lotDowntimes.isEmpty()) {
                lines.add(new ExportDetailLine(lot, null));
            } else {
                lotDowntimes.forEach(downtime -> lines.add(new ExportDetailLine(lot, downtime)));
            }
        }
        downtimes.stream()
                .filter(downtime -> lots.stream().noneMatch(lot -> sameLotNo(downtime.lotNo(), lot.lotNo())))
                .forEach(downtime -> lines.add(new ExportDetailLine(null, downtime)));
        return lines.isEmpty() ? List.of(new ExportDetailLine(null, null)) : lines;
    }

    private boolean sameLotNo(String left, String right) {
        return String.valueOf(left == null ? "" : left).trim().equals(String.valueOf(right == null ? "" : right).trim());
    }

    private String dailyTargetEfficiencyFormula(Row row, int lastRowIndex) {
        int rowNumber = row.getRowNum() + 1;
        return "SUM(" + cellRef(rowNumber, 20) + ":" + cellRef(lastRowIndex + 1, 20)
                + ")/" + cellRef(rowNumber, 18);
    }

    private String cellRef(int rowNumber, int columnIndex) {
        return CellReference.convertNumToColString(columnIndex) + rowNumber;
    }

    private String employmentStatusLabel(String value) {
        return "TRAINEE".equals(value) ? "Học việc" : "Làm bình thường";
    }

    private Map<Long, String> exportProcessNames(List<ProductionReportResponse> reports) {
        List<Long> ids = reports.stream().filter(report -> report.processIds() != null)
                .flatMap(report -> report.processIds().stream()).distinct().toList();
        if (ids.isEmpty()) return Map.of();
        return productProcessRepository.findAllById(ids).stream()
                .collect(java.util.stream.Collectors.toMap(ProductProcess::getId, this::exportProcessCode, (first, second) -> first));
    }

    private String formatProcesses(List<Long> processIds, Map<Long, String> processNameById) {
        if (processIds == null || processIds.isEmpty()) {
            return null;
        }
        return processIds.stream()
                .map(processNameById::get)
                .filter(value -> value != null && !value.isBlank())
                .collect(java.util.stream.Collectors.joining("\uff1b "));
    }

    private String exportProcessCode(ProductProcess process) {
        if (process.getProcessCode() != null && !process.getProcessCode().isBlank()) {
            return process.getProcessCode();
        }
        return process.getProcess();
    }

    // private int lotLineCount(ProductionReportResponse report) {
    //     return Math.max(effectiveLots(report).size(), 1);
    // }

    // private int downtimeLineCount(ProductionReportResponse report) {
    //     return Math.max(effectiveDowntimes(report).size(), 1);
    // }

    private List<ProductionReportLotDto> effectiveLots(ProductionReportResponse report) {
        if (report.lots() != null && !report.lots().isEmpty()) {
            return report.lots();
        }
        return List.of(new ProductionReportLotDto(
                null,
                report.lotNo(),
                report.inputQuantity(),
                report.goodQuantity(),
                report.defectQuantity(),
                report.internalDefectQuantity(),
                report.externalDefectQuantity()
        ));
    }

    // private String formatLotInputQuantities(ProductionReportResponse report) {
    //     return effectiveLots(report).stream()
    //             .map(lot -> String.valueOf(safeNumber(lot.inputQuantity())))
    //             .collect(java.util.stream.Collectors.joining("\n"));
    // }

    // private String formatLotGoodQuantities(ProductionReportResponse report) {
    //     return effectiveLots(report).stream()
    //             .map(lot -> String.valueOf(safeNumber(lot.goodQuantity())))
    //             .collect(java.util.stream.Collectors.joining("\n"));
    // }

    // private String formatLotDefects(ProductionReportResponse report) {
    //     return effectiveLots(report).stream()
    //             .map(lot -> String.valueOf(lotDefectQuantity(lot)))
    //             .collect(java.util.stream.Collectors.joining("\n"));
    // }

    // private String formatLotInternalDefects(ProductionReportResponse report) {
    //     return effectiveLots(report).stream()
    //             .map(lot -> String.valueOf(safeNumber(lot.internalDefectQuantity())))
    //             .collect(java.util.stream.Collectors.joining("\n"));
    // }

    // private String formatLotExternalDefects(ProductionReportResponse report) {
    //     return effectiveLots(report).stream()
    //             .map(lot -> String.valueOf(safeNumber(lot.externalDefectQuantity())))
    //             .collect(java.util.stream.Collectors.joining("\n"));
    // }

    // private String formatLotNos(ProductionReportResponse report) {
    //     return effectiveLots(report).stream()
    //             .map(lot -> lot.lotNo() == null || lot.lotNo().isBlank() ? "-" : lot.lotNo())
    //             .collect(java.util.stream.Collectors.joining("\n"));
    // }

    private int lotDefectQuantity(ProductionReportLotDto lot) {
        if (lot.defectQuantity() != null) {
            return safeNumber(lot.defectQuantity());
        }
        return safeNumber(lot.internalDefectQuantity()) + safeNumber(lot.externalDefectQuantity());
    }

    private int safeNumber(Integer value) {
        return value != null ? value : 0;
    }

    private List<ProductionReportDowntimeDto> effectiveDowntimes(ProductionReportResponse report) {
        if (report.downtimes() != null && !report.downtimes().isEmpty()) {
            return report.downtimes();
        }
        if (report.downtimeReason() == null || report.downtimeReason().isBlank()) {
            return java.util.Collections.emptyList();
        }
        List<String> reasons = splitTextValues(report.downtimeReason());
        if (reasons.isEmpty()) {
            return java.util.Collections.emptyList();
        }
        return java.util.stream.IntStream.range(0, reasons.size())
                .mapToObj(index -> {
                    String reasonText = reasons.get(index);
                    Integer minutes = extractDowntimeMinutes(reasonText);
                    return new ProductionReportDowntimeDto(
                            null,
                            null,
                            stripDowntimeMinutes(reasonText),
                            minutes != null ? minutes : (index == 0 ? report.downtimeMinutes() : 0),
                            null
                    );
                })
                .toList();
    }

    // private String formatDowntimeReasons(ProductionReportResponse report) {
    //     List<ProductionReportDowntimeDto> downtimes = effectiveDowntimes(report);
    //     if (downtimes.isEmpty()) {
    //         return report.downtimeReason();
    //     }
    //     return downtimes.stream()
    //             .map(item -> item.reason() == null || item.reason().isBlank() ? "-" : item.reason())
    //             .collect(java.util.stream.Collectors.joining("\n"));
    // }

    // private String formatDowntimeMinutes(ProductionReportResponse report) {
    //     List<ProductionReportDowntimeDto> downtimes = effectiveDowntimes(report);
    //     if (downtimes.isEmpty()) {
    //         return null;
    //     }
    //     return downtimes.stream()
    //             .map(item -> item.minutes() != null && item.minutes() > 0 ? String.valueOf(item.minutes()) : "-")
    //             .collect(java.util.stream.Collectors.joining("\n"));
    // }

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

    private ProductionCalculationResponse calculateFallback(ProductionReportResponse report) {
        return formulaService.calculate(new ProductionCalculationRequest(
                parseDate(report.reportDate()),
                report.lineCode(),
                report.shiftName(),
                report.machineCode(),
                report.partNumber(),
                report.partName(),
                report.cycleTimeSeconds(),
                report.processIds(),
                report.totalOperatingMinutes(),
                report.downtimeMinutes(),
                report.inputQuantity(),
                report.goodQuantity(),
                report.defectQuantity(),
                report.internalDefectQuantity(),
                report.externalDefectQuantity(),
                report.company(),
                report.lotNo(),
                report.responsibleLeader(),
                report.employmentStatus(),
                report.downtimeReason(),
                null,
                report.deductionPercent(),
                report.shiftStandardTimeMinutes(),
                report.dailyTargetQuantity(),
                report.dailyTargetDayQuantity(),
                report.productionEfficiency(),
                report.dailyTargetEfficiency(),
                report.availabilityRate(),
                report.performanceRate(),
                report.qualityRate(),
                report.oee(),
                report.evaluationLabel(),
                report.lots(),
                report.downtimes()
        ), report.shiftStandardTimeMinutes());
    }

    private LocalDate parseDate(String value) {
        if (value == null || value.isBlank()) return null;
        try {
            return LocalDate.parse(value);
        } catch (DateTimeParseException ignored) {
            return null;
        }
    }

    private BigDecimal firstNonNull(BigDecimal value, BigDecimal fallback) {
        return value != null ? value : fallback;
    }

    private BigDecimal floorQuantity(BigDecimal value) {
        return value == null ? null : value.setScale(0, RoundingMode.DOWN);
    }

    private void setValue(Cell cell, String value, CellStyle style) {
        if (value != null) cell.setCellValue(value);
        cell.setCellStyle(style);
    }

    private void setValue(Cell cell, Integer value, CellStyle style) {
        if (value != null) cell.setCellValue(value);
        cell.setCellStyle(style);
    }

    private void setValue(Cell cell, BigDecimal value, CellStyle style) {
        if (value != null) cell.setCellValue(value.doubleValue());
        cell.setCellStyle(style);
    }

    private void setValue(Cell cell, LocalDateTime value, CellStyle style) {
        if (value != null) {
            int minutes = value.toLocalTime().getHour() * 60 + value.toLocalTime().getMinute();
            cell.setCellValue(minutes / 1440.0);
        }
        cell.setCellStyle(style);
    }

    private void setFormula(Cell cell, String formula, CellStyle style) {
        cell.setCellFormula(formula);
        cell.setCellStyle(style);
    }

    private CellStyle createHeaderStyle(Workbook workbook) {
        Font font = workbook.createFont();
        font.setBold(true);
        font.setColor(IndexedColors.WHITE.getIndex());
        font.setFontHeightInPoints((short) 10);

        CellStyle style = workbook.createCellStyle();
        style.setFillForegroundColor(IndexedColors.DARK_BLUE.getIndex());
        style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        style.setFont(font);
        style.setAlignment(HorizontalAlignment.CENTER);
        style.setVerticalAlignment(VerticalAlignment.CENTER);
        style.setWrapText(true);
        setThinBorders(style);
        return style;
    }

    private CellStyle createTextStyle(Workbook workbook) {
        CellStyle style = workbook.createCellStyle();
        style.setVerticalAlignment(VerticalAlignment.CENTER);
        setThinBorders(style);
        return style;
    }

    private CellStyle createWrappedTextStyle(Workbook workbook) {
        CellStyle style = createTextStyle(workbook);
        style.setWrapText(true);
        return style;
    }

    private CellStyle createMultilineStyle(Workbook workbook) {
        CellStyle style = createWrappedTextStyle(workbook);
        style.setAlignment(HorizontalAlignment.CENTER);
        return style;
    }

    private CellStyle createDecimalStyle(Workbook workbook) {
        CellStyle style = createTextStyle(workbook);
        style.setAlignment(HorizontalAlignment.RIGHT);
        DataFormat format = workbook.createDataFormat();
        style.setDataFormat(format.getFormat("0.00"));
        return style;
    }

    private CellStyle createPercentStyle(Workbook workbook) {
        CellStyle style = createTextStyle(workbook);
        style.setAlignment(HorizontalAlignment.RIGHT);
        DataFormat format = workbook.createDataFormat();
        style.setDataFormat(format.getFormat("0.00%"));
        return style;
    }

    private CellStyle createIntStyle(Workbook workbook) {
        CellStyle style = createTextStyle(workbook);
        style.setAlignment(HorizontalAlignment.RIGHT);
        DataFormat format = workbook.createDataFormat();
        style.setDataFormat(format.getFormat("0"));
        return style;
    }

    private CellStyle createDateStyle(Workbook workbook) {
        CellStyle style = createTextStyle(workbook);
        DataFormat format = workbook.createDataFormat();
        style.setDataFormat(format.getFormat("yyyy/mm/dd"));
        return style;
    }

    private CellStyle createTimeStyle(Workbook workbook) {
        CellStyle style = createTextStyle(workbook);
        DataFormat format = workbook.createDataFormat();
        style.setDataFormat(format.getFormat("hh:mm"));
        return style;
    }

    private void setThinBorders(CellStyle style) {
        style.setBorderTop(BorderStyle.THIN);
        style.setBorderBottom(BorderStyle.THIN);
        style.setBorderLeft(BorderStyle.THIN);
        style.setBorderRight(BorderStyle.THIN);
        style.setTopBorderColor(IndexedColors.BLACK.getIndex());
        style.setBottomBorderColor(IndexedColors.BLACK.getIndex());
        style.setLeftBorderColor(IndexedColors.BLACK.getIndex());
        style.setRightBorderColor(IndexedColors.BLACK.getIndex());
    }
}
