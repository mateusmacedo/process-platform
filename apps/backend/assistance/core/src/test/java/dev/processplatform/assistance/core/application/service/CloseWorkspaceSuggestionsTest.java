package dev.processplatform.assistance.core.application.service;

import static dev.processplatform.assistance.core.support.TestAwait.awaitResult;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;

import org.junit.jupiter.api.Test;

import dev.processplatform.assistance.core.domain.model.Suggestion;
import dev.processplatform.assistance.core.domain.model.SuggestionFailure;
import dev.processplatform.assistance.core.domain.model.WorkspaceClosure;
import dev.processplatform.assistance.core.domain.port.out.PendingSuggestions;
import io.smallrye.mutiny.Uni;

class CloseWorkspaceSuggestionsTest {

  private static final WorkspaceClosure CLOSURE = new WorkspaceClosure(
      Scenario.WORKSPACE, "e-1", Scenario.NOW);

  private final Scenario scenario = new Scenario();
  private final Suggestion pending = scenario.pending();

  @Test
  void marksTheWorkspaceAndEndsWhatWasWaiting() {
    int ended = close(CLOSURE, stillPending());

    Suggestion stored = stored();
    assertEquals(1, ended);
    assertEquals(CLOSURE, scenario.closures.closure(Scenario.WORKSPACE));
    assertEquals(SuggestionFailure.WORKSPACE_DELETED, stored.failure());
    assertNull(stored.material());
  }

  @Test
  void discardsThePartsOfWhatWasWaiting() {
    close(CLOSURE, stillPending());

    assertEquals(List.of(pending.id()), scenario.store.discarded());
  }

  @Test
  void changesNothingWhenTheDeliveryRepeats() {
    close(CLOSURE, stillPending());

    int ended = close(
        new WorkspaceClosure(Scenario.WORKSPACE, "e-2",
            Scenario.NOW.plusSeconds(60)),
        stillPending());

    assertEquals(0, ended);
    assertEquals(CLOSURE, scenario.closures.closure(Scenario.WORKSPACE));
  }

  @Test
  void doesNotCountTheSuggestionThatEndedInTheMeantime() {
    scenario.store.seed(pending.cancelled());

    int ended = close(CLOSURE,
        workspace -> Uni.createFrom().item(List.of(pending)));

    assertEquals(0, ended);
    assertNull(stored().failure());
  }

  private PendingSuggestions stillPending() {
    return workspace -> Uni.createFrom()
        .item(() -> stored().isPending() ? List.of(stored()) : List.of());
  }

  private Suggestion stored() {
    return scenario.store.stored(Scenario.WORKSPACE, pending.id());
  }

  private int close(WorkspaceClosure closure, PendingSuggestions waiting) {
    return awaitResult(new CloseWorkspaceSuggestions(scenario.closures,
        waiting, scenario.store)
        .execute(new CloseWorkspaceSuggestions.Command(closure)));
  }
}
