package dev.processplatform.assistance.core.domain.model;

import static dev.processplatform.assistance.core.domain.model.FillSamples.FIELD;
import static dev.processplatform.assistance.core.domain.model.FillSamples.INSTRUCTIONS;
import static dev.processplatform.assistance.core.domain.model.FillSamples.MOTIVE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.assistance.core.AssistanceError;
import dev.processplatform.idempotency.IdempotencyKey;

/** O pedido de preenchimento e o que dele vai ao modelo. */
class FillMaterialTest {

  private static final Instant NOW = Instant.parse("2026-12-29T12:00:00Z");

  @Test
  void acceptsTheBlankTextAndTheBaseWithoutProcess() {
    SuggestionRequest request = FillSamples.request(null);

    assertEquals("", request.text());
  }

  @Test
  void refusesTheFillRequestWithoutTheTarget() {
    SuggestionBase base = new SuggestionBase(null, 0, 0, List.of());
    SuggestionSelection nothing = SuggestionSelection.nothing();
    List<GivenAnswer> answers = List.of();
    Optional<FillTarget> noTarget = Optional.empty();
    AssistanceError error = assertThrows(AssistanceError.class,
        () -> new SuggestionRequest(SuggestionIntent.FILL_FIELD, "", answers,
            base,
            nothing, noTarget));

    assertEquals(AssistanceError.Code.INVALID_INPUT, error.code());
  }

  @Test
  void refusesTheTargetInAnIntentionThatChangesTheDesign() {
    SuggestionBase base = new SuggestionBase(null, 0, 0, List.of());
    SuggestionSelection nothing = SuggestionSelection.nothing();
    List<GivenAnswer> answers = List.of();
    Optional<FillTarget> target = Optional
        .of(new FillTarget(FillSamples.TASK, FIELD));
    AssistanceError error = assertThrows(AssistanceError.class,
        () -> new SuggestionRequest(SuggestionIntent.DESCRIBE_PROCESS,
            "Descreva", answers,
            base,
            nothing,
            target));

    assertEquals(AssistanceError.Code.INVALID_INPUT, error.code());
  }

  @Test
  void keepsTheSourcesInTheOrderTaskProcessAndCard() {
    List<FillSource> sources = FillSamples.sources();

    Suggestion suggestion = requested(
        List.of(sources.get(2), sources.get(1), sources.get(0)), 100_000);

    assertEquals(sources, suggestion.material().sources());
    assertEquals(Optional.of(new FillTarget(FillSamples.TASK, FIELD)),
        suggestion.material().target());
    assertEquals(SuggestionStatus.PENDING, suggestion.status());
    assertEquals(NOW.plus(Duration.ofMinutes(2)), suggestion.deadline());
  }

  @Test
  void leavesOutTheSourceThatDoesNotFitTheContext() {
    List<FillSource> sources = FillSamples.sources();
    FillSource huge = new FillSource("s3", FillSource.Kind.CARD, "Descricao",
        "x".repeat(10_000));

    Suggestion suggestion = requested(
        List.of(sources.get(0), sources.get(1), huge), 2_000);

    assertEquals(sources.subList(0, 2), suggestion.material().sources());
  }

  @Test
  void sendsTheSourcesAndTheAskedFieldToTheModelWithoutOwnerIds() {
    Suggestion suggestion = FillSamples.pending(new WorkspaceId("w-oculto"),
        new PersonId("p-oculta"), "Cite a troca do disco", NOW);

    Map<String, Object> input = ModelInput.of(SuggestionIntent.FILL_FIELD,
        suggestion.selection(), suggestion.material());

    String sent = input.toString();
    assertEquals("fillField", input.get("intent"));
    assertEquals("Cite a troca do disco", input.get("text"));
    assertTrue(sent.contains(INSTRUCTIONS), sent);
    assertTrue(sent.contains(MOTIVE), sent);
    assertTrue(sent.contains("1000"), sent);
    assertTrue(sent.contains(FIELD), sent);
    assertFalse(sent.contains(FillSamples.TASK), sent);
    assertFalse(sent.contains(FillSamples.CARD), sent);
    assertFalse(sent.contains("w-oculto"), sent);
    assertFalse(sent.contains("p-oculta"), sent);
  }

  private static Suggestion requested(List<FillSource> sources,
      int contextLength) {
    WorkspaceId workspace = new WorkspaceId("w-1");
    PersonId person = new PersonId("p-ana");
    Suggestion.Origin origin = new Suggestion.Origin(
        SuggestionId.of(workspace, person, new IdempotencyKey("fill-key")),
        workspace, person, "hash-fill");
    return Suggestion.requestedFill(origin, FillSamples.request(""), sources,
        new RequestLimits(400, contextLength, Duration.ofMinutes(2),
            Duration.ofHours(1)),
        NOW);
  }
}
