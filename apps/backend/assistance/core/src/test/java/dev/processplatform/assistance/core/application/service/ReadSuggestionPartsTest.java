package dev.processplatform.assistance.core.application.service;

import static dev.processplatform.assistance.core.support.TestAwait.awaitResult;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import dev.processplatform.assistance.core.AssistanceError;
import dev.processplatform.assistance.core.domain.model.PartKind;
import dev.processplatform.assistance.core.domain.model.Suggestion;
import dev.processplatform.assistance.core.domain.model.SuggestionPart;
import dev.processplatform.assistance.core.domain.port.out.SuggestionPartsAfter;
import io.smallrye.mutiny.Uni;

class ReadSuggestionPartsTest {

  private static final SuggestionPart PART = new SuggestionPart(3,
      PartKind.UNDERSTANDING, null, null, "Compra", null, null, "", 0, "");

  private final Scenario scenario = new Scenario();
  private final Suggestion pending = scenario.pending();
  private final List<Integer> asked = new ArrayList<>();
  private final SuggestionPartsAfter parts = (workspace, id, seq) -> {
    asked.add(seq);
    return Uni.createFrom().item(seq < 3 ? List.of(PART) : List.of());
  };

  @Test
  void readsThePartsAfterTheSequence() {
    assertEquals(List.of(PART), read(2));
    assertEquals(List.of(2), asked);
  }

  @Test
  void readsFromTheStartForANegativeSequence() {
    read(-5);

    assertEquals(List.of(0), asked);
  }

  @Test
  void readsNothingBeyondTheLastPart() {
    assertTrue(read(99).isEmpty());
  }

  @Test
  void showsNoPartOfAnExpiredSuggestion() {
    scenario.clock.advance(Duration.ofHours(1));

    assertTrue(read(0).isEmpty());
    assertTrue(asked.isEmpty());
  }

  @Test
  void showsNoPartOfACancelledSuggestion() {
    awaitResult(new CancelSuggestion(scenario.grants, scenario.store,
        scenario.store, scenario.openRequests, scenario.clock).execute(
            new CancelSuggestion.Command(Scenario.WORKSPACE, pending.id())));

    assertTrue(read(0).isEmpty());
    assertTrue(asked.isEmpty());
  }

  @Test
  void readsNothingForWhoeverMayNotSeeTheSuggestion() {
    scenario.grants.actAs(FakeGrants.BRUNO);

    assertThrows(AssistanceError.class, () -> read(0));
    assertTrue(asked.isEmpty());
  }

  private List<SuggestionPart> read(int after) {
    Suggestion readable = awaitResult(new ReadSuggestion(scenario.grants,
        scenario.store, scenario.store, scenario.clock).execute(
            new ReadSuggestion.Command(Scenario.WORKSPACE, pending.id())));
    return awaitResult(new ReadSuggestionParts(parts)
        .execute(new ReadSuggestionParts.Command(readable, after)));
  }
}
