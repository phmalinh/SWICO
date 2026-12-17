package com.swico.swico.dto;

import java.math.BigDecimal;
import java.util.List;

public record ProductWithProcessesResponse(
        Long id,
        String code,
        String name,
        String customer,
        BigDecimal cycleTimeSeconds,
        List<ProcessDto> processes
) {}