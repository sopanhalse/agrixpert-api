package com.agrixpert.crops.internal;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

import com.agrixpert.crops.ActivityType;
import com.agrixpert.crops.CropStage;
import com.agrixpert.farms.AreaUnit;
import com.agrixpert.farms.IrrigationType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.net.URI;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;

enum YieldUnit {
	KG, QUINTAL, TONNE
}

/** {@code names} by language code, e.g. {"en": "Cotton", "hi": "कपास"}. */
record CropResponse(@Schema(requiredMode = REQUIRED) UUID id, @Schema(requiredMode = REQUIRED) String code,
		@Schema(requiredMode = REQUIRED) Map<String, String> names, @Schema(requiredMode = REQUIRED) String category) {
}

/** {@code id} is optional: send a client UUID to make retries safe. */
record CycleRequest(
		UUID id,
		@NotNull UUID cropId,
		@Size(max = 120) String variety,
		@NotNull @Positive @Digits(integer = 8, fraction = 2) BigDecimal area,
		@NotNull AreaUnit areaUnit,
		@NotNull LocalDate sowingDate,
		LocalDate expectedHarvestDate,
		@Size(max = 120) String seedSource,
		IrrigationType irrigationMethod,
		@NotNull CropStage stage,
		@Size(max = 120) String previousCrop) {
}

/** All fields optional: yield, cost and revenue are filled when known (spec 3.3). */
record CloseCycleRequest(
		@PositiveOrZero @Digits(integer = 10, fraction = 2) BigDecimal yieldQuantity,
		YieldUnit yieldUnit,
		@PositiveOrZero @Digits(integer = 10, fraction = 2) BigDecimal costInr,
		@PositiveOrZero @Digits(integer = 10, fraction = 2) BigDecimal revenueInr) {
}

record CycleResponse(
		@Schema(requiredMode = REQUIRED) UUID id,
		@Schema(requiredMode = REQUIRED) UUID farmId,
		@Schema(requiredMode = REQUIRED) CropResponse crop,
		String variety,
		@Schema(requiredMode = REQUIRED) BigDecimal area,
		@Schema(requiredMode = REQUIRED) AreaUnit areaUnit,
		@Schema(requiredMode = REQUIRED) LocalDate sowingDate,
		LocalDate expectedHarvestDate,
		String seedSource,
		IrrigationType irrigationMethod,
		@Schema(requiredMode = REQUIRED) CropStage stage,
		String previousCrop,
		@Schema(requiredMode = REQUIRED, allowableValues = { "ACTIVE", "CLOSED" }) String status,
		Instant closedAt,
		BigDecimal yieldQuantity,
		YieldUnit yieldUnit,
		BigDecimal costInr,
		BigDecimal revenueInr,
		@Schema(requiredMode = REQUIRED) Instant createdAt) {
}

/** {@code photoUploadId} comes from POST /uploads/presign with purpose CROP_ACTIVITY_PHOTO. */
record ActivityRequest(
		UUID id,
		@NotNull ActivityType type,
		@NotNull LocalDate activityDate,
		@Size(max = 2000) String notes,
		UUID photoUploadId) {
}

/** {@code photoUrl} is a signed link valid for a few minutes. */
record ActivityResponse(
		@Schema(requiredMode = REQUIRED) UUID id,
		@Schema(requiredMode = REQUIRED) UUID cycleId,
		@Schema(requiredMode = REQUIRED) ActivityType type,
		@Schema(requiredMode = REQUIRED) LocalDate activityDate,
		String notes,
		URI photoUrl,
		@Schema(requiredMode = REQUIRED) Instant createdAt) {
}
