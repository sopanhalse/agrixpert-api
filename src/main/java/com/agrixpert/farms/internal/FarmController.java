package com.agrixpert.farms.internal;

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
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Farms of the signed-in farmer (spec 3.2). Experts get read access through consultations in M4. */
@RestController
@RequestMapping("/api/v1/farms")
@PreAuthorize("hasRole('FARMER')")
@Tag(name = "Farms")
class FarmController {

	private final FarmService service;

	FarmController(FarmService service) {
		this.service = service;
	}

	@PostMapping
	@Operation(summary = "Create a farm. 201 when created, 200 when a farm with this client id already exists.")
	ResponseEntity<FarmResponse> create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody FarmRequest request) {
		FarmService.Created result = service.create(userId(jwt), request);
		return ResponseEntity.status(result.isNew() ? HttpStatus.CREATED : HttpStatus.OK).body(result.farm());
	}

	@GetMapping
	List<FarmResponse> list(@AuthenticationPrincipal Jwt jwt) {
		return service.list(userId(jwt));
	}

	@GetMapping("/{farmId}")
	FarmResponse get(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID farmId) {
		return service.get(farmId, userId(jwt));
	}

	@PutMapping("/{farmId}")
	FarmResponse update(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID farmId,
			@Valid @RequestBody FarmRequest request) {
		return service.update(farmId, userId(jwt), request);
	}

	@DeleteMapping("/{farmId}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	@Operation(summary = "Archive a farm. Its history is kept.")
	void archive(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID farmId) {
		service.archive(farmId, userId(jwt));
	}

	@PostMapping("/{farmId}/soil-reports")
	@ResponseStatus(HttpStatus.CREATED)
	SoilReportResponse addSoilReport(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID farmId,
			@Valid @RequestBody SoilReportRequest request) {
		return service.addSoilReport(farmId, userId(jwt), request);
	}

	@GetMapping("/{farmId}/soil-reports")
	List<SoilReportResponse> soilReports(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID farmId) {
		return service.soilReports(farmId, userId(jwt));
	}

	private static UUID userId(Jwt jwt) {
		return CurrentUser.from(jwt).userId();
	}
}
