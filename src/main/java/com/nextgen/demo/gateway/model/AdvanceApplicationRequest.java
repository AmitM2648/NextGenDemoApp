package com.nextgen.demo.gateway.model;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;

public record AdvanceApplicationRequest(
        @NotBlank String employeeId,
        @Min(1) double amount,
        @NotBlank String reason
) {
}
