package dev.processplatform.assistance.core.domain.model;

import static dev.processplatform.assistance.core.domain.model.FillSamples.FIELD;
import static dev.processplatform.assistance.core.domain.model.FillSamples.INSTRUCTIONS;
import static dev.processplatform.assistance.core.domain.model.FillSamples.VALUE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import dev.processplatform.idempotency.IdempotencyKey;
import org.junit.jupiter.api.Test;

/** O aviso de dado omitido é do servidor, e não do que o modelo declara. */
class FillOmittedDataTest {

  private static final Instant NOW = Instant.parse("2026-12-29T12:00:00Z");
  private static final String OMITTED_DATA = "Parte dos dados da tarefa ou do "
      + "cartão ficou de fora e não entrou na sugestão.";

  @Test
  void saysThatDataOfTheOwnerWasLeftOutWhenTheModelDeclaresNothing() {
    Suggestion suggestion = requested(FillSamples.sources(), 2, 6_000);

    assertEquals(List.of(OMITTED_DATA), limitationsOf(suggestion));
  }

  @Test
  void saysThatDataWasLeftOutWhenASourceDidNotFitTheContext() {
    List<FillSource> sources = List.of(FillSamples.sources().get(0),
        new FillSource("s2", FillSource.Kind.CARD, "Descricao",
            "x".repeat(10_000)));
    Suggestion suggestion = requested(sources, 0, 2_000);

    assertEquals(List.of(OMITTED_DATA), limitationsOf(suggestion));
  }

  @Test
  void keepsTheLimitationOfTheModelBesideTheOneOfTheServer() {
    Suggestion suggestion = requested(FillSamples.sources(), 1, 6_000);

    assertEquals(List.of("Falta a data", OMITTED_DATA),
        limitationsOf(suggestion, "Falta a data"));
  }

  @Test
  void saysNothingWhenNothingWasLeftOut() {
    Suggestion suggestion = requested(FillSamples.sources(), 0, 6_000);

    assertEquals(List.of(), limitationsOf(suggestion));
  }

  private static Suggestion requested(List<FillSource> sources,
      int omittedByOwner, int contextLength) {
    WorkspaceId workspace = new WorkspaceId("w-1");
    PersonId person = new PersonId("p-ana");
    Suggestion.Origin origin = new Suggestion.Origin(
        SuggestionId.of(workspace, person, new IdempotencyKey("fill-key")),
        workspace, person, "hash-fill");
    return Suggestion.requestedFill(origin, FillSamples.request(""), sources,
        omittedByOwner, new RequestLimits(400, contextLength,
            Duration.ofMinutes(2), Duration.ofHours(1)),
        NOW);
  }

  private static List<String> limitationsOf(Suggestion suggestion,
      String... declaredByTheModel) {
    ProposalVerdict verdict = suggestion.reviewParts(List.of(
        FillSamples.understood(INSTRUCTIONS).numbered(1),
        FillSamples.valued(FIELD, VALUE, declaredByTheModel).numbered(2)));
    assertNull(verdict.refusal());
    return verdict.proposal().explanation().limitations();
  }
}
