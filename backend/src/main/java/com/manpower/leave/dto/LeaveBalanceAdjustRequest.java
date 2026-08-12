package com.manpower.leave.dto;

import jakarta.validation.constraints.NotBlank;
import java.math.BigDecimal;

public record LeaveBalanceAdjustRequest(BigDecimal grantedDays, BigDecimal usedDays, @NotBlank String reason) {
}
