package com.agrixpert.problems.internal;

import com.agrixpert.shared.security.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Problems")
class ProblemController {

	private final ProblemCatalog catalog;
	private final ProblemService problems;

	ProblemController(ProblemCatalog catalog, ProblemService problems) {
		this.catalog = catalog;
		this.problems = problems;
	}

	@GetMapping("/problem-categories")
	@Operation(summary = "Problem categories with their questions, for pickers")
	List<ProblemCategoryResponse> problemCategories() {
		return catalog.active();
	}

	@PostMapping("/problems")
	@PreAuthorize("hasRole('FARMER')")
	@Operation(summary = "Report a crop problem with 1 to 5 photos. 201 when created, 200 when this client id already exists.")
	ResponseEntity<ProblemResponse> report(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody ProblemRequest request) {
		ProblemService.Result result = problems.report(CurrentUser.from(jwt).userId(), request);
		return ResponseEntity.status(result.isNew() ? HttpStatus.CREATED : HttpStatus.OK).body(result.body());
	}

	@GetMapping("/problems")
	@PreAuthorize("hasRole('FARMER')")
	@Operation(summary = "The caller's reported problems, newest first; optionally of one crop cycle")
	List<ProblemSummaryResponse> listProblems(@AuthenticationPrincipal Jwt jwt,
			@RequestParam(required = false) UUID cycleId) {
		return problems.list(CurrentUser.from(jwt).userId(), cycleId);
	}

	@GetMapping("/problems/{problemId}")
	@PreAuthorize("hasRole('FARMER')")
	@Operation(summary = "One reported problem")
	ProblemResponse getProblem(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID problemId) {
		return problems.get(problemId, CurrentUser.from(jwt).userId());
	}

	@GetMapping("/problems/{problemId}/suggested-type")
	@PreAuthorize("hasRole('FARMER')")
	@Operation(summary = "Suggested expert type (preliminary, not advice), chosen by fixed rules. 403 SUGGESTION_CONSENT_REQUIRED if the farmer did not allow suggestions.")
	SuggestedTypeResponse suggestedType(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID problemId) {
		return problems.suggestedType(problemId, CurrentUser.from(jwt).userId());
	}
}
