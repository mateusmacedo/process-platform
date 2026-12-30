package dev.processplatform.assistance.core.application.service;

import static dev.processplatform.assistance.core.support.TestAwait.awaitResult;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.Test;

import dev.processplatform.assistance.core.domain.model.Suggestion;
import io.smallrye.mutiny.Uni;

class ListOpenSuggestionsTest {

  private final Scenario scenario = new Scenario();
  private final Suggestion pending = scenario.pending();

  @Test
  void listsThePendingOnesOfTheWorkspace() {
    assertEquals(List.of(pending.id()), listed(null));
  }

  @Test
  void listsOnlyThoseOfTheAskedProcess() {
    assertEquals(List.of(pending.id()), listed(Scenario.PROCESS));
    assertEquals(List.of(), listed("p-2"));
  }

  @Test
  void leavesOutWhatWhoAsksMayNotRead() {
    scenario.grants.actAs(FakeGrants.BRUNO);

    assertEquals(List.of(), listed(null));
  }

  @Test
  void leavesOutWhatNoLongerWaits() {
    scenario.clock.advance(Duration.ofHours(1));

    assertEquals(List.of(), listed(null));
  }

  private List<Object> listed(String processId) {
    ListOpenSuggestions list = new ListOpenSuggestions(scenario.grants,
        scenario.store,
        workspace -> Uni.createFrom().item(List.of(pending)),
        scenario.clock);
    return awaitResult(list.execute(
        new ListOpenSuggestions.Command(Scenario.WORKSPACE, processId)))
        .stream().<Object>map(Suggestion::id).toList();
  }
}
