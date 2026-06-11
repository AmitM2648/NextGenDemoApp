package com.nextgen.demo.gateway.model;

import jakarta.validation.constraints.NotBlank;

public record HumanActionRequest(
        @NotBlank String actionByEmployeeId,
        @NotBlank String action,
        String remarks
) {
}
