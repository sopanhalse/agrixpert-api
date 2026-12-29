package com.agrixpert.problems.internal;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** {@code names} by language code, like crops. */
record ProblemCategoryResponse(@Schema(requiredMode = REQUIRED) UUID id, @Schema(requiredMode = REQUIRED) String code,
		@Schema(requiredMode = REQUIRED) Map<String, String> names,
		@Schema(requiredMode = REQUIRED) List<ProblemQuestionResponse> questions) {
}

record ProblemQuestionResponse(@Schema(requiredMode = REQUIRED) String code,
		@Schema(requiredMode = REQUIRED) Map<String, String> names,
		@Schema(requiredMode = REQUIRED) List<ProblemOptionResponse> options) {
}

record ProblemOptionResponse(@Schema(requiredMode = REQUIRED) String code,
		@Schema(requiredMode = REQUIRED) Map<String, String> names) {
}

/**
 * {@code id} is optional: send a client UUID to make retries safe. {@code answers} maps a question
 * code of the category to one of its option codes; questions may be left out.
 */
record ProblemRequest(
		UUID id,
		@NotNull UUID cycleId,
		@NotNull UUID categoryId,
		@Size(max = 1000) String description,
		@Size(max = 10) Map<String, String> answers,
		@NotNull @Size(min = 1, max = 5) List<@NotNull UUID> photoUploadIds) {
}

/** A name in every language, for a crop, category or specialization. */
record NamedItem(@Schema(requiredMode = REQUIRED) UUID id, @Schema(requiredMode = REQUIRED) String code,
		@Schema(requiredMode = REQUIRED) Map<String, String> names) {
}

record ProblemAnswerResponse(@Schema(requiredMode = REQUIRED) String questionCode,
		@Schema(requiredMode = REQUIRED) Map<String, String> question,
		@Schema(requiredMode = REQUIRED) String optionCode, @Schema(requiredMode = REQUIRED) Map<String, String> answer) {
}

/** Preliminary, not advice: chosen by fixed rules from the category and the crop (spec 3.5). */
record SuggestedTypeResponse(@Schema(requiredMode = REQUIRED) NamedItem suggested,
		@Schema(requiredMode = REQUIRED) List<NamedItem> alternatives) {
}

record ProblemSummaryResponse(
		@Schema(requiredMode = REQUIRED) UUID id,
		@Schema(requiredMode = REQUIRED) UUID farmId,
		@Schema(requiredMode = REQUIRED) UUID cycleId,
		@Schema(requiredMode = REQUIRED) NamedItem crop,
		@Schema(requiredMode = REQUIRED) NamedItem category,
		@Schema(requiredMode = REQUIRED) Instant createdAt) {
}

record ProblemResponse(
		@Schema(requiredMode = REQUIRED) UUID id,
		@Schema(requiredMode = REQUIRED) UUID farmId,
		@Schema(requiredMode = REQUIRED) UUID cycleId,
		@Schema(requiredMode = REQUIRED) NamedItem crop,
		@Schema(requiredMode = REQUIRED) NamedItem category,
		String description,
		@Schema(requiredMode = REQUIRED) List<ProblemAnswerResponse> answers,
		@Schema(requiredMode = REQUIRED) List<URI> photoUrls,
		@Schema(description = "Left out if the farmer has not allowed suggestions") SuggestedTypeResponse suggestedType,
		@Schema(requiredMode = REQUIRED) Instant createdAt) {
}
