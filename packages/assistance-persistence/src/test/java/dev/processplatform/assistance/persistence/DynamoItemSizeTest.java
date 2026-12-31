package dev.processplatform.assistance.persistence;

import static dev.processplatform.assistance.core.support.TestAwait.awaitResult;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verifyNoInteractions;

import java.util.List;

import org.junit.jupiter.api.Test;

import dev.processplatform.assistance.core.application.service.Scenario;
import dev.processplatform.assistance.core.domain.model.Proposal;
import dev.processplatform.assistance.core.domain.model.ProposalJson;
import dev.processplatform.assistance.core.domain.model.Suggestion;
import dev.processplatform.assistance.core.domain.model.SuggestionMaterial;
import dev.processplatform.assistance.core.support.MovingClock;
import io.smallrye.mutiny.Uni;

class DynamoItemSizeTest {

  /** 300 mil caracteres que passam de 400 KB só quando contados em bytes. */
  private static final String TOO_LARGE = "á".repeat(300_000);

  private final MockedDynamo dynamo = new MockedDynamo();
  private final DynamoSuggestions suggestions = new DynamoSuggestions(
      dynamo.client, new TableName("assistance"),
      new MovingClock(Scenario.NOW));
  private final Suggestion pending = new Scenario().pending();
  private final Suggestion attempted = pending
      .attempted(Scenario.NOW.plusSeconds(55));

  @Test
  void refusesASuggestionThatDoesNotFitInAnItem() {
    dynamo.writes();

    assertRefused(suggestions.create(withText(TOO_LARGE)));
  }

  @Test
  void refusesAPartThatDoesNotFitInAnItem() {
    dynamo.transactionsCanceled();

    assertRefused(suggestions.append(attempted,
        SampleParts.explanation(1, TOO_LARGE),
        Scenario.NOW.plusSeconds(90)));
  }

  @Test
  void refusesAProposalThatDoesNotFitInAnItem() {
    dynamo.writes();
    Proposal proposal = Proposal
        .ofValues(new ProposalJson().explained(TOO_LARGE));

    assertRefused(suggestions.conclude(attempted.ready(proposal)));
  }

  private void assertRefused(Uni<Boolean> write) {
    RuntimeException refused = assertThrows(RuntimeException.class,
        () -> awaitResult(write));

    assertTrue(refused.getMessage().contains("400 KB"), refused.getMessage());
    verifyNoInteractions(dynamo.client);
  }

  private Suggestion withText(String text) {
    return new Suggestion(pending.id(), pending.workspace(), pending.person(),
        pending.requestHash(), pending.intent(), pending.base(),
        pending.selection(),
        new SuggestionMaterial(text, List.of(), pending.material().design()),
        pending.status(), null, null, null, 0, null, pending.requestedAt(),
        pending.deadline(), pending.expiresAt(), pending.activity());
  }
}
