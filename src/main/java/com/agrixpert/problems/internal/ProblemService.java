package com.agrixpert.problems.internal;

import com.agrixpert.crops.CropDirectory;
import com.agrixpert.crops.CropDirectory.CropSummary;
import com.agrixpert.crops.CycleAccess;
import com.agrixpert.crops.CycleAccess.CycleRef;
import com.agrixpert.experts.SpecializationDirectory;
import com.agrixpert.experts.SpecializationDirectory.SpecializationSummary;
import com.agrixpert.media.MediaLibrary;
import com.agrixpert.media.MediaPurpose;
import com.agrixpert.problems.ProblemEvents.ProblemReported;
import com.agrixpert.problems.internal.ProblemStore.Problem;
import com.agrixpert.shared.web.ApiException;
import com.agrixpert.users.ConsentType;
import com.agrixpert.users.Consents;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Problems reported by farmers (spec 3.4). Only the farmer who reported a problem can read it;
 * experts get access through a consultation in M4.
 */
@Service
class ProblemService {

	private final ProblemStore problems;
	private final ProblemCatalog catalog;
	private final ExpertTypeSuggester suggester;
	private final SpecializationDirectory specializations;
	private final CycleAccess cycles;
	private final CropDirectory crops;
	private final MediaLibrary media;
	private final Consents consents;
	private final ApplicationEventPublisher events;
	private final Clock clock;

	ProblemService(ProblemStore problems, ProblemCatalog catalog, ExpertTypeSuggester suggester,
			SpecializationDirectory specializations, CycleAccess cycles, CropDirectory crops, MediaLibrary media,
			Consents consents, ApplicationEventPublisher events, Clock clock) {
		this.problems = problems;
		this.catalog = catalog;
		this.suggester = suggester;
		this.specializations = specializations;
		this.cycles = cycles;
		this.crops = crops;
		this.media = media;
		this.consents = consents;
		this.events = events;
		this.clock = clock;
	}

	@Transactional
	Result report(UUID userId, ProblemRequest request) {
		if (request.id() != null) {
			var existing = problems.find(request.id());
			if (existing.isPresent()) {
				return alreadyReported(existing.get(), userId);
			}
		}
		// A closed cycle is fine: storage problems start after the harvest.
		CycleRef cycle = cycles.requireOwned(request.cycleId(), userId);
		ProblemCategoryResponse category = catalog.active()
			.stream()
			.filter(c -> c.id().equals(request.categoryId()))
			.findFirst()
			.orElseThrow(() -> ApiException.badRequest("PROBLEM_CATEGORY_NOT_FOUND", "Unknown problem category"));
		Map<String, String> answers = request.answers() == null ? Map.of() : request.answers();
		answers.forEach((question, option) -> requireValidAnswer(category, question, option));

		String description = request.description() == null || request.description().isBlank() ? null
				: request.description().strip();
		UUID suggested = consents.isGranted(userId, ConsentType.EXPERT_TYPE_SUGGESTION)
				? suggester.suggest(category.id(), cycle.cropId()).getFirst().id() : null;
		// PostgreSQL keeps microseconds; the response of the create and of later reads should match.
		Instant now = Instant.now(clock).truncatedTo(ChronoUnit.MICROS);
		Problem problem = new Problem(request.id() == null ? UUID.randomUUID() : request.id(), userId, cycle.farmId(),
				cycle.id(), cycle.cropId(), category.id(), description, answers,
				suggested, now);
		if (!problems.insert(problem)) {
			return alreadyReported(problems.find(problem.id()).orElseThrow(), userId);
		}
		int position = 0;
		for (UUID uploadId : request.photoUploadIds()) {
			UUID mediaId = media.attach(uploadId, userId, MediaPurpose.PROBLEM_PHOTO).id();
			problems.addPhoto(problem.id(), mediaId, position++, now);
		}
		events.publishEvent(new ProblemReported(cycle.farmId(), problem.id(), cycle.id(), userId, category.code(),
				position));
		return new Result(response(problem), true);
	}

	@Transactional(readOnly = true)
	List<ProblemSummaryResponse> list(UUID userId, UUID cycleId) {
		List<Problem> found = problems.findByReporter(userId, cycleId);
		Map<UUID, NamedItem> cropNames = crops.findAll(found.stream().map(Problem::cropId).collect(Collectors.toSet()))
			.stream()
			.map(ProblemService::named)
			.collect(Collectors.toMap(NamedItem::id, Function.identity()));
		Map<UUID, ProblemCatalog.Entry> categories = catalog.all();
		return found.stream()
			.map(p -> new ProblemSummaryResponse(p.id(), p.farmId(), p.cycleId(), cropNames.get(p.cropId()),
					named(categories.get(p.categoryId()).category()), p.createdAt()))
			.toList();
	}

	@Transactional(readOnly = true)
	ProblemResponse get(UUID problemId, UUID userId) {
		return response(owned(problemId, userId));
	}

	@Transactional(readOnly = true)
	SuggestedTypeResponse suggestedType(UUID problemId, UUID userId) {
		SuggestedTypeResponse type = suggestedType(owned(problemId, userId));
		if (type == null) {
			throw ApiException.forbidden("SUGGESTION_CONSENT_REQUIRED", "The farmer did not allow suggestions");
		}
		return type;
	}

	private Problem owned(UUID problemId, UUID userId) {
		return problems.find(problemId)
			.filter(p -> p.reportedBy().equals(userId))
			.orElseThrow(() -> ApiException.notFound("PROBLEM_NOT_FOUND", "Problem not found"));
	}

	private Result alreadyReported(Problem existing, UUID userId) {
		if (!existing.reportedBy().equals(userId)) {
			throw ApiException.conflict("ID_CONFLICT", "This id is already in use");
		}
		return new Result(response(existing), false);
	}

	private static void requireValidAnswer(ProblemCategoryResponse category, String question, String option) {
		boolean valid = category.questions()
			.stream()
			.filter(q -> q.code().equals(question))
			.flatMap(q -> q.options().stream())
			.anyMatch(o -> o.code().equals(option));
		if (!valid) {
			throw ApiException.badRequest("PROBLEM_ANSWER_INVALID", "This answer does not belong to the category");
		}
	}

	private ProblemResponse response(Problem p) {
		return new ProblemResponse(p.id(), p.farmId(), p.cycleId(),
				named(crops.findAll(List.of(p.cropId())).getFirst()),
				named(catalog.all().get(p.categoryId()).category()), p.description(), answers(p),
				problems.photos(p.id()).stream().map(media::downloadUrl).toList(), suggestedType(p), p.createdAt());
	}

	/** Answers with their labels, in the order the category asks them. */
	private List<ProblemAnswerResponse> answers(Problem p) {
		if (p.answers().isEmpty()) {
			return List.of();
		}
		Map<String, ProblemQuestionResponse> questions = catalog.questions();
		List<String> order = catalog.all().get(p.categoryId()).category().questions().stream()
			.map(ProblemQuestionResponse::code)
			.toList();
		return p.answers()
			.entrySet()
			.stream()
			.sorted(java.util.Comparator.comparingInt(e -> {
				int index = order.indexOf(e.getKey());
				return index < 0 ? order.size() : index;
			}))
			.flatMap(e -> questions.get(e.getKey())
				.options()
				.stream()
				.filter(o -> o.code().equals(e.getValue()))
				.map(o -> new ProblemAnswerResponse(e.getKey(), questions.get(e.getKey()).names(), o.code(), o.names())))
			.toList();
	}

	/** Keeps the suggestion made at report time even if an admin changes the rules later. */
	private SuggestedTypeResponse suggestedType(Problem p) {
		if (p.suggestedSpecializationId() == null) {
			return null;
		}
		NamedItem suggested = named(specializations.summaries(List.of(p.suggestedSpecializationId())).getFirst());
		List<NamedItem> alternatives = suggester.suggest(p.categoryId(), p.cropId())
			.stream()
			.filter(s -> !s.id().equals(suggested.id()))
			.map(ProblemService::named)
			.toList();
		return new SuggestedTypeResponse(suggested, alternatives);
	}

	private static NamedItem named(CropSummary c) {
		return new NamedItem(c.id(), c.code(), c.names());
	}

	private static NamedItem named(ProblemCategoryResponse c) {
		return new NamedItem(c.id(), c.code(), c.names());
	}

	private static NamedItem named(SpecializationSummary s) {
		return new NamedItem(s.id(), s.code(), s.names());
	}

	record Result(ProblemResponse body, boolean isNew) {
	}
}
