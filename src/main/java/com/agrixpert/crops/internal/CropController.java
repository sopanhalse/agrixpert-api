package com.agrixpert.crops.internal;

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
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Crops")
class CropController {

	private final CropCatalog catalog;
	private final CycleService cycles;

	CropController(CropCatalog catalog, CycleService cycles) {
		this.catalog = catalog;
		this.cycles = cycles;
	}

	@GetMapping("/crops")
	@Operation(summary = "Crop master data, for pickers")
	List<CropResponse> crops() {
		return catalog.active();
	}

	@PostMapping("/farms/{farmId}/cycles")
	@PreAuthorize("hasRole('FARMER')")
	@Operation(summary = "Start a crop cycle. 201 when created, 200 when this client id already exists.")
	ResponseEntity<CycleResponse> create(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID farmId,
			@Valid @RequestBody CycleRequest request) {
		CycleService.Result<CycleResponse> result = cycles.create(farmId, userId(jwt), request);
		return ResponseEntity.status(result.isNew() ? HttpStatus.CREATED : HttpStatus.OK).body(result.body());
	}

	@GetMapping("/farms/{farmId}/cycles")
	@PreAuthorize("hasRole('FARMER')")
	List<CycleResponse> list(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID farmId) {
		return cycles.list(farmId, userId(jwt));
	}

	@GetMapping("/cycles/{cycleId}")
	@PreAuthorize("hasRole('FARMER')")
	CycleResponse get(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID cycleId) {
		return cycles.get(cycleId, userId(jwt));
	}

	@PutMapping("/cycles/{cycleId}")
	@PreAuthorize("hasRole('FARMER')")
	CycleResponse update(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID cycleId,
			@Valid @RequestBody CycleRequest request) {
		return cycles.update(cycleId, userId(jwt), request);
	}

	@PostMapping("/cycles/{cycleId}/close")
	@PreAuthorize("hasRole('FARMER')")
	@Operation(summary = "Close a cycle after harvest, with optional yield, cost and revenue")
	CycleResponse close(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID cycleId,
			@Valid @RequestBody CloseCycleRequest request) {
		return cycles.close(cycleId, userId(jwt), request);
	}

	@PostMapping("/cycles/{cycleId}/activities")
	@PreAuthorize("hasRole('FARMER')")
	@Operation(summary = "Log an activity, optionally with one photo. 201 when created, 200 for a retried client id.")
	ResponseEntity<ActivityResponse> logActivity(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID cycleId,
			@Valid @RequestBody ActivityRequest request) {
		CycleService.Result<ActivityResponse> result = cycles.logActivity(cycleId, userId(jwt), request);
		return ResponseEntity.status(result.isNew() ? HttpStatus.CREATED : HttpStatus.OK).body(result.body());
	}

	@GetMapping("/cycles/{cycleId}/activities")
	@PreAuthorize("hasRole('FARMER')")
	@Operation(summary = "The cycle's timeline, oldest first")
	List<ActivityResponse> activities(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID cycleId) {
		return cycles.activities(cycleId, userId(jwt));
	}

	private static UUID userId(Jwt jwt) {
		return CurrentUser.from(jwt).userId();
	}
}
