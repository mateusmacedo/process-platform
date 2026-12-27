package dev.processplatform.run.core.application.service;

import static dev.processplatform.process.graph.domain.model.StartGraphs.alternatives;
import static dev.processplatform.run.core.RunSamples.await;
import static dev.processplatform.run.core.domain.model.StartSamples.ACTIVATED;
import static dev.processplatform.run.core.domain.model.StartSamples.BINDING;
import static dev.processplatform.run.core.domain.model.StartSamples.BOARD;
import static dev.processplatform.run.core.domain.model.StartSamples.PROCESS;
import static dev.processplatform.run.core.domain.model.StartSamples.PROCESS_NAME;
import static dev.processplatform.run.core.domain.model.StartSamples.WORKSPACE;
import static dev.processplatform.run.core.domain.model.StartSamples.binding;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.ScriptedExpressions;
import dev.processplatform.process.graph.domain.model.StartGraphs;
import dev.processplatform.process.graph.domain.model.StartSchedule;
import dev.processplatform.run.core.domain.model.CausalChain;
import dev.processplatform.run.core.domain.model.LastStart;
import dev.processplatform.run.core.domain.model.StartClock;
import dev.processplatform.run.core.domain.model.StartFiring;
import dev.processplatform.run.core.domain.model.StartOccurrence;
import dev.processplatform.run.core.domain.model.StartResult;
import dev.processplatform.run.core.domain.model.StartSamples;
import dev.processplatform.run.core.domain.model.StartSubscription;

/** O disparo de um Início por tempo no instante marcado. */
class FireTimerStartTest {

  private static final StartSubscription HOURLY = StartSamples.byCycle("s-1",
      "R/PT1H");
  private static final StartClock CLOCK = HOURLY.clock().orElseThrow();
  private static final Instant SECOND = ACTIVATED.plusSeconds(7200);

  private final StartRig rig = new StartRig(new ScriptedExpressions());

  @BeforeEach
  void subscribeTheStart() {
    rig.processes().publish(PROCESS, PROCESS_NAME,
        alternatives(StartGraphs.byCycle("s-1", "R/PT1H")));
    rig.subscriptions().put(binding(HOURLY));
  }

  private Optional<StartFiring> fire(String bindingKey, String node,
      StartClock clock) {
    return await(rig.timerStarts().execute(new FireTimerStart.Command(
        WORKSPACE, BOARD, bindingKey, node, clock, 1, SECOND)));
  }

  @Test
  void theOccurrenceIsTheMarkedInstantAndCountsForTheNextOne() {
    StartFiring firing = fire(BINDING.key(), "s-1", CLOCK).orElseThrow();

    StartOccurrence expected = new StartOccurrence(binding(HOURLY), HOURLY,
        "2026-12-10T14:00:00Z", SECOND, Map.of(), CausalChain.person());
    assertEquals(StartFiring.fired(expected), firing);
    assertEquals(expected.id(),
        rig.occurrences().requested().getFirst().correlationId());
    LastStart last = await(rig.subscriptions().lastIn(WORKSPACE, BOARD))
        .getFirst();
    assertEquals(SECOND, last.at());
    assertEquals(Optional.of(new LastStart.Count(ACTIVATED, 2)), last.count());
  }

  @Test
  void theSameInstantFiredAgainIsRepeated() {
    fire(BINDING.key(), "s-1", CLOCK);

    assertEquals(StartResult.REPEATED,
        fire(BINDING.key(), "s-1", CLOCK).orElseThrow().result());
    assertEquals(List.of("b-1/k-buy/s-1/2026-12-10T14:00:00Z"),
        rig.requested());
  }

  @Test
  void theBindingWithoutThatStartOrThatScheduleDoesNotFire() {
    StartClock changed = new StartClock(new StartSchedule(null, "R/PT2H", null),
        ACTIVATED);

    assertEquals(Optional.empty(), fire("k-gone", "s-1", CLOCK));
    assertEquals(Optional.empty(), fire(BINDING.key(), "s-9", CLOCK));
    assertEquals(Optional.empty(), fire(BINDING.key(), "s-1", changed));
    assertEquals(List.of(), rig.requested());
  }
}
