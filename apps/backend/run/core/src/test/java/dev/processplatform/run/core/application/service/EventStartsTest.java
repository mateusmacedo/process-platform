package dev.processplatform.run.core.application.service;

import static dev.processplatform.process.graph.domain.model.StartGraphs.alternatives;
import static dev.processplatform.process.graph.domain.model.StartGraphs.bySignal;
import static dev.processplatform.run.core.RunSamples.await;
import static dev.processplatform.run.core.domain.model.StartSamples.ACTIVATED;
import static dev.processplatform.run.core.domain.model.StartSamples.BINDING;
import static dev.processplatform.run.core.domain.model.StartSamples.PROCESS;
import static dev.processplatform.run.core.domain.model.StartSamples.PROCESS_NAME;
import static dev.processplatform.run.core.domain.model.StartSamples.WORKSPACE;
import static dev.processplatform.run.core.domain.model.StartSamples.bindingOf;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.EventDefinition;
import dev.processplatform.process.graph.domain.model.ScriptedExpressions;
import dev.processplatform.run.core.application.service.EventStarts.Event;
import dev.processplatform.run.core.domain.model.BindingRef;
import dev.processplatform.run.core.domain.model.CausalChain;
import dev.processplatform.run.core.domain.model.RecordedStart;
import dev.processplatform.run.core.domain.model.StartFiring;
import dev.processplatform.run.core.domain.model.StartOccurrence;
import dev.processplatform.run.core.domain.model.StartSamples;

/** Os Inícios que o nome de um sinal ou de uma mensagem alcança. */
class EventStartsTest {

  private static final String NAME = "parada";
  private static final BindingRef OTHER = new BindingRef("k-other", 1);

  private final StartRig rig = new StartRig(new ScriptedExpressions());

  @BeforeEach
  void subscribeTwoBindings() {
    rig.processes().publish(PROCESS, PROCESS_NAME,
        alternatives(bySignal("s-1", NAME), bySignal("s-2", NAME)));
    rig.subscriptions().put(bindingOf(BINDING,
        StartSamples.bySignal("s-1", NAME), StartSamples.bySignal("s-2", NAME),
        StartSamples.byMessage("s-3", NAME)));
    rig.subscriptions()
        .put(bindingOf(OTHER, StartSamples.bySignal("s-1", NAME)));
  }

  private static Event signal(String name, boolean byRun, CausalChain chain) {
    return new Event(WORKSPACE, EventDefinition.Type.SIGNAL, name, "evt-1",
        Map.of("motivo", "chuva"), byRun, chain, "corr-1");
  }

  @Test
  void eachStartListeningToTheSignalFires() {
    List<StartFiring> firings = await(
        rig.events().fireEach(signal(NAME, false, CausalChain.person())));

    assertEquals(
        List.of("b-1/k-buy/s-1/evt-1", "b-1/k-buy/s-2/evt-1",
            "b-1/k-other/s-1/evt-1"),
        firings.stream().map(firing -> firing.occurrence().id()).toList());
    StartOccurrence first = firings.getFirst().occurrence();
    assertEquals(Map.of("motivo", "chuva"), first.values());
    assertEquals(ACTIVATED, first.at());
    assertEquals("corr-1",
        rig.occurrences().requested().getFirst().correlationId());
  }

  @Test
  void onlyTheFirstStartOfTheNameFiresWhenOneIsEnough() {
    Optional<StartFiring> firing = await(
        rig.events().fireOne(signal(NAME, false, CausalChain.person())));

    assertEquals("b-1/k-buy/s-1/evt-1",
        firing.orElseThrow().occurrence().id());
    assertEquals(1, rig.requested().size());
  }

  @Test
  void theNameThatNoStartListensToFiresNothing() {
    Event event = signal("outra", false, CausalChain.person());

    assertEquals(List.of(), await(rig.events().fireEach(event)));
    assertEquals(Optional.empty(), await(rig.events().fireOne(event)));
  }

  @Test
  void theEventOfARunMakesTheChainOneDeeperAndTheOneFromOutsideDoesNot() {
    CausalChain chain = CausalChain.of(2, "auto-1");

    StartFiring byRun = await(rig.events().fireOne(signal(NAME, true, chain)))
        .orElseThrow();
    StartFiring outside = await(rig.events().fireOne(new Event(WORKSPACE,
        EventDefinition.Type.SIGNAL, NAME, "evt-2", Map.of(), false, chain,
        "corr-1"))).orElseThrow();

    assertEquals(CausalChain.of(3, "auto-1"), byRun.occurrence().chain());
    assertEquals(chain, outside.occurrence().chain());
  }

  @Test
  void tellsWhatAnEarlierDeliveryOfTheEventStarted() {
    StartFiring firing = await(
        rig.events().fireOne(signal(NAME, false, CausalChain.person())))
        .orElseThrow();

    assertEquals(
        List.of(new RecordedStart(firing.occurrence().id(),
            firing.occurrence().run(), ACTIVATED)),
        await(rig.events().firedBefore(WORKSPACE, "evt-1")));
    assertEquals(List.of(),
        await(rig.events().firedBefore(WORKSPACE, "evt-2")));
  }
}
