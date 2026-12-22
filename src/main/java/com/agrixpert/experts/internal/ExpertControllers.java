package com.agrixpert.experts.internal;

import com.agrixpert.experts.VerificationStatus;
import com.agrixpert.shared.security.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** The signed-in expert's profile, documents and submission for verification. */
@RestController
@RequestMapping("/api/v1/experts/me")
@Tag(name = "Expert account")
@PreAuthorize("hasRole('EXPERT')")
class MyExpertController {

	private final ExpertService service;

	MyExpertController(ExpertService service) {
		this.service = service;
	}

	@GetMapping
	MyExpertResponse me(@AuthenticationPrincipal Jwt jwt) {
		return service.me(CurrentUser.from(jwt).userId());
	}

	@PutMapping("/profile")
	@Operation(summary = "Create or replace the profile. Allowed in DRAFT and NEEDS_MORE_DOCUMENTS.")
	MyExpertResponse saveProfile(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody ExpertProfileRequest request) {
		return service.saveProfile(CurrentUser.from(jwt).userId(), request);
	}

	@PostMapping("/documents")
	@ResponseStatus(HttpStatus.CREATED)
	@Operation(summary = "Attach an uploaded verification document (purpose EXPERT_DOCUMENT)")
	MyExpertResponse addDocument(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody AddDocumentRequest request) {
		return service.addDocument(CurrentUser.from(jwt).userId(), request);
	}

	@DeleteMapping("/documents/{documentId}")
	MyExpertResponse removeDocument(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID documentId) {
		return service.removeDocument(CurrentUser.from(jwt).userId(), documentId);
	}

	@PostMapping("/submit")
	@Operation(summary = "Send the profile and documents for verification (DRAFT or NEEDS_MORE_DOCUMENTS → PENDING)")
	MyExpertResponse submit(@AuthenticationPrincipal Jwt jwt) {
		return service.submit(CurrentUser.from(jwt).userId());
	}
}

/** Verified experts only. Unverified, rejected and suspended experts are never returned. */
@RestController
@RequestMapping("/api/v1")
@Tag(name = "Experts")
class ExpertDirectoryController {

	private final ExpertService service;

	ExpertDirectoryController(ExpertService service) {
		this.service = service;
	}

	@GetMapping("/experts")
	@PreAuthorize("hasAnyRole('FARMER', 'EXPERT', 'ADMIN')")
	@Operation(summary = "Verified experts, optionally filtered. Ranking and paging arrive in M3.")
	List<PublicExpertResponse> list(@AuthenticationPrincipal Jwt jwt,
			@RequestParam(required = false) UUID specializationId,
			@RequestParam(required = false) UUID cropId,
			@RequestParam(required = false) @Pattern(regexp = "[a-z]{2}") String language) {
		return service.directory(CurrentUser.from(jwt).userId(), specializationId, cropId, language);
	}

	@GetMapping("/experts/{expertId}")
	@PreAuthorize("hasAnyRole('FARMER', 'EXPERT', 'ADMIN')")
	PublicExpertResponse get(@PathVariable UUID expertId) {
		return service.publicProfile(expertId);
	}

	@GetMapping("/specializations")
	List<SpecializationResponse> specializations() {
		return service.specializations();
	}
}

@RestController
@RequestMapping("/api/v1/admin/experts")
@Tag(name = "Admin: expert verification")
@PreAuthorize("hasRole('ADMIN')")
class AdminExpertController {

	private final VerificationService service;

	AdminExpertController(VerificationService service) {
		this.service = service;
	}

	@GetMapping
	@Operation(summary = "Verification queue, oldest submission first. Default status: PENDING and UNDER_REVIEW.")
	List<AdminExpertSummary> queue(@RequestParam(required = false) List<VerificationStatus> status) {
		return service.queue(status);
	}

	@GetMapping("/{expertId}")
	AdminExpertDetail detail(@PathVariable UUID expertId) {
		return service.detail(expertId);
	}

	@PostMapping("/{expertId}/documents/{documentId}/link")
	@Operation(summary = "Short-lived link to open one document. Each request is audit-logged.")
	DocumentLinkResponse documentLink(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID expertId,
			@PathVariable UUID documentId) {
		return service.documentLink(CurrentUser.from(jwt).userId(), expertId, documentId);
	}

	@PostMapping("/{expertId}/review")
	@Operation(summary = "Approve, reject, request documents, suspend or reactivate. Audit-logged with the reason.")
	AdminExpertDetail review(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID expertId,
			@Valid @RequestBody ReviewRequest request) {
		return service.review(CurrentUser.from(jwt).userId(), expertId, request);
	}
}
