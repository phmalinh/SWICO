package com.swico.swico.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.math.BigDecimal;
import java.util.List;

public record PivotDetailExportRequest(
        @NotBlank @Size(max = 31) String sheetName,
        @NotNull @Size(min = 7, max = 7) List<@NotBlank String> headers,
        @NotNull @Size(min = 1, max = 1048575) List<@NotNull @Valid DetailRow> rows,
        @Valid EmployeeSheet employees
) {
    public record DetailRow(
            @NotBlank String partNumber,
            @NotBlank String processCode,
            @NotNull LocalDate workDate,
            @Min(0) long inputQuantity,
            @Min(0) long goodQuantity,
            @Min(0) long internalDefectQuantity,
            @Min(0) long externalDefectQuantity
    ) {}

    public record EmployeeSheet(
            @NotBlank @Size(max = 31) String sheetName,
            @NotNull @Size(min = 8, max = 8) List<@NotBlank String> headers,
            @NotNull @Size(min = 1, max = 1048575) List<@NotNull @Valid EmployeeRow> rows
    ) {}

    public record EmployeeRow(
            @NotBlank String responsibleLeader,
            @NotBlank String operatorName,
            @NotNull LocalDate workDate,
            @NotNull BigDecimal productionEfficiency,
            BigDecimal availabilityRate,
            @NotNull BigDecimal performanceRate,
            @NotNull BigDecimal qualityRate,
            @NotNull BigDecimal oee
    ) {}
}
