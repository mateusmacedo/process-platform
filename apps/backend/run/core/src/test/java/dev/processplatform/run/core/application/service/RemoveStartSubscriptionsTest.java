package dev.processplatform.run.core.application.service;

import static dev.processplatform.run.core.RunSamples.await;
import static dev.processplatform.run.core.domain.model.StartSamples.BINDING;
import static dev.processplatform.run.core.domain.model.StartSamples.BOARD;
import static dev.processplatform.run.core.domain.model.StartSamples.WORKSPACE;
import static dev.processplatform.run.core.domain.model.StartSamples.bindingOf;
import static dev.processplatform.run.core.domain.model.StartSamples.byCycle;
import static dev.processplatform.run.core.domain.model.StartSamples.bySignal;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.run.core.application.service.RemoveStartSubscriptions.Removal;
import dev.processplatform.run.core.domain.model.BindingRef;
import dev.processplatform.run.core.domain.model.BoardId;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/** As inscrições que saem com o vínculo ou com o workspace. */
class RemoveStartSubscriptionsTest {

  private static final BindingRef OTHER = new BindingRef("k-other", 1);

  private final InMemoryStartSubscriptions subscriptions = new InMemoryStartSubscriptions();
  private final FakeStartTimers timers = new FakeStartTimers();
  private final RemoveStartSubscriptions remove = new RemoveStartSubscriptions(
      subscriptions, timers);

  private int activeBindings() {
    return await(subscriptions.activeIn(WORKSPACE)).size();
  }

  @Test
  void theRemovedBindingLosesTheStartsAndTheTimers() {
    subscriptions.put(bindingOf(BINDING, byCycle("s-1", "R/PT1H"),
        bySignal("s-2", "parada")));
    subscriptions.put(bindingOf(OTHER, bySignal("s-1", "parada")));

    Removal removal = await(remove.ofBinding(WORKSPACE, BOARD, BINDING));

    assertEquals(new Removal(false, 1, 2, 1), removal);
    assertEquals(List.of("close k-buy@3 s-1 removed"), timers.taken());
    assertEquals(1, activeBindings());
  }

  @Test
  void theRemovalWithoutASubscriptionStillKeepsTheVersion() {
    Removal removal = await(remove.ofBinding(WORKSPACE, BOARD, BINDING));

    assertEquals(new Removal(false, 0, 0, 0), removal);
    assertEquals(3,
        await(subscriptions.of(WORKSPACE, BOARD, BINDING.key())).version());
  }

  @Test
  void theRemovalOlderThanTheBindingChangesNothing() {
    subscriptions.put(bindingOf(BINDING, byCycle("s-1", "R/PT1H")));

    Removal removal = await(remove.ofBinding(WORKSPACE, BOARD,
        new BindingRef(BINDING.key(), 2)));

    assertEquals(new Removal(true, 0, 0, 0), removal);
    assertEquals(List.of(), timers.taken());
    assertEquals(1, activeBindings());
  }

  @Test
  void theRemovalThatLostTheRaceIsOutdated() {
    InMemoryStartSubscriptions overtaken = new InMemoryStartSubscriptions() {
      @Override
      public Uni<Boolean> retire(WorkspaceId workspace, BoardId board,
          BindingRef binding) {
        return Uni.createFrom().item(false);
      }
    };

    assertEquals(new Removal(true, 0, 0, 0),
        await(new RemoveStartSubscriptions(overtaken, timers)
            .ofBinding(WORKSPACE, BOARD, BINDING)));
  }

  @Test
  void theDeletedWorkspaceLosesEachBindingItHad() {
    subscriptions.put(bindingOf(BINDING, byCycle("s-1", "R/PT1H"),
        bySignal("s-2", "parada")));
    subscriptions.put(bindingOf(OTHER, byCycle("s-1", "R/PT1H")));

    Removal removal = await(remove.ofWorkspace(WORKSPACE));

    assertEquals(new Removal(false, 2, 3, 2), removal);
    assertEquals(
        List.of("close k-buy@3 s-1 workspace_deleted",
            "close k-other@1 s-1 workspace_deleted"),
        timers.taken());
    assertEquals(0, activeBindings());
    assertEquals(Optional.empty(),
        await(subscriptions.of(WORKSPACE, BOARD, OTHER.key())).active());
  }

  @Test
  void theWorkspaceWithoutBindingsHasNothingToRemove() {
    assertEquals(new Removal(false, 0, 0, 0),
        await(remove.ofWorkspace(WORKSPACE)));
  }
}
