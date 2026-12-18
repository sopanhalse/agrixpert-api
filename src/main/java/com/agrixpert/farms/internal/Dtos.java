package com.agrixpert.farms.internal;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

import com.agrixpert.farms.AreaUnit;
import com.agrixpert.farms.IrrigationType;
import com.agrixpert.farms.SoilType;
import com.agrixpert.farms.Tenure;
import com.agrixpert.farms.WaterSource;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.net.URI;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Create or update a farm. {@code id} is optional on create: when the app sends its own UUID, a
 * retried request returns the farm created the first time. Coordinates need LOCATION consent.
 */
record FarmRequest(
		UUID id,
		@NotBlank @Size(max = 120) String name,
		@NotBlank @Size(max = 100) String state,
		@NotBlank @Size(max = 100) String district,
		@NotBlank @Size(max = 100) String taluka,
		@NotBlank @Size(max = 100) String village,
		@DecimalMin("-90") @DecimalMax("90") @Digits(integer = 3, fraction = 6) BigDecimal latitude,
		@DecimalMin("-180") @DecimalMax("180") @Digits(integer = 3, fraction = 6) BigDecimal longitude,
		@NotNull @Positive @Digits(integer = 8, fraction = 2) BigDecimal area,
		@NotNull AreaUnit areaUnit,
		SoilType soilType,
		IrrigationType irrigationType,
		WaterSource waterSource,
		Tenure tenure) {
}

record FarmResponse(
		@Schema(requiredMode = REQUIRED) UUID id,
		@Schema(requiredMode = REQUIRED, example = "FRM-000123") String farmCode,
		@Schema(requiredMode = REQUIRED) String name,
		@Schema(requiredMode = REQUIRED) String state,
		@Schema(requiredMode = REQUIRED) String district,
		@Schema(requiredMode = REQUIRED) String taluka,
		@Schema(requiredMode = REQUIRED) String village,
		BigDecimal latitude,
		BigDecimal longitude,
		@Schema(requiredMode = REQUIRED) BigDecimal area,
		@Schema(requiredMode = REQUIRED) AreaUnit areaUnit,
		SoilType soilType,
		IrrigationType irrigationType,
		WaterSource waterSource,
		Tenure tenure,
		@Schema(requiredMode = REQUIRED) Instant createdAt) {
}

record SoilReportRequest(@NotNull UUID uploadId, @NotNull @PastOrPresent LocalDate reportDate,
		@Size(max = 2000) String notes) {
}

/** {@code fileUrl} is a signed link valid for a few minutes; fetch the list again for a fresh one. */
record SoilReportResponse(@Schema(requiredMode = REQUIRED) UUID id,
		@Schema(requiredMode = REQUIRED) LocalDate reportDate, String notes,
		@Schema(requiredMode = REQUIRED) URI fileUrl) {
}
