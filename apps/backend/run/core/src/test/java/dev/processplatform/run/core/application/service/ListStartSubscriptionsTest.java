package dev.processplatform.run.core.application.service;

import static dev.processplatform.run.core.RunSamples.assertFails;
import static dev.processplatform.run.core.RunSamples.await;
import static dev.processplatform.run.core.domain.model.StartSamples.ACTIVATED;
import static dev.processplatform.run.core.domain.model.StartSamples.BINDING;
import static dev.processplatform.run.core.domain.model.StartSamples.BOARD;
import static dev.processplatform.run.core.domain.model.StartSamples.PROCESS;
import static dev.processplatform.run.core.domain.model.StartSamples.PROCESS_NAME;
import static dev.processplatform.run.core.domain.model.StartSamples.WORKSPACE;
import static dev.processplatform.run.core.domain.model.StartSamples.binding;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.run.core.RunError.Code;
import dev.processplatform.run.core.application.service.ListStartSubscriptions.Listed;
import dev.processplatform.run.core.domain.model.BoardId;
import dev.processplatform.run.core.domain.model.LastStart;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.RunPermission;
import dev.processplatform.run.core.domain.model.StartBinding;
import dev.processplatform.run.core.domain.model.StartSamples;
import dev.processplatform.run.core.domain.model.StartSubscription;

/** O que a tela do vínculo lê dos Inícios por evento de um quadro. */
class ListStartSubscriptionsTest {

  private static final StartSubscription HOURLY = StartSamples.byCycle("s-1",
      "R/PT1H");
  private static final StartSubscription SIGNAL = StartSamples.bySignal("s-2",
      "parada");

  private final FakeGrants grants = new FakeGrants();
  private final InMemoryStartSubscriptions subscriptions = new InMemoryStartSubscriptions();
  private final ListStartSubscriptions list = new ListStartSubscriptions(grants,
      subscriptions);
  private final ListStartSubscriptions.Command command = new ListStartSubscriptions.Command(
      WORKSPACE, BOARD);

  @Test
  void listsTheBindingsOfTheBoardWithTheNextAndTheLastOccurrence() {
    grants.allow(WORKSPACE, RunPermission.READ);
    StartBinding mine = binding(HOURLY, SIGNAL);
    subscriptions.put(mine);
    subscriptions.put(new StartBinding(WORKSPACE, new BoardId("b-2"), BINDING,
        PROCESS, PROCESS_NAME, ACTIVATED, List.of(SIGNAL)));
    LastStart last = new LastStart(BOARD, BINDING.key(), "s-1",
        ACTIVATED.plusSeconds(3600), Optional.of(new RunId("r-1")),
        Optional.empty(), Optional.of(new LastStart.Count(ACTIVATED, 1)));
    await(subscriptions.occurred(WORKSPACE, last));

    List<Listed> listed = await(list.execute(command));

    assertEquals(List.of(new Listed(mine, List.of(last))), listed);
    Listed only = listed.getFirst();
    assertEquals(Optional.of(ACTIVATED.plusSeconds(7200)),
        only.nextOf(HOURLY));
    assertEquals(Optional.of(last), only.lastOf(HOURLY));
    assertEquals(Optional.empty(), only.nextOf(SIGNAL));
    assertEquals(Optional.empty(), only.lastOf(SIGNAL));
  }

  @Test
  void readingNeedsTheReadPermission() {
    grants.allow(WORKSPACE, RunPermission.MANAGE);

    assertFails(Code.FORBIDDEN, list.execute(command));
  }
}
