package dev.processplatform.run.persistence;

import static dev.processplatform.run.persistence.RunSamples.ANA;
import static dev.processplatform.run.persistence.RunSamples.STORED;
import static dev.processplatform.run.persistence.RunSamples.WORKSPACE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.run.core.domain.model.CausalChain;
import dev.processplatform.run.core.domain.model.Occurrence;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.RunFact.PauseRequested;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

class RunChainTest {

  private static final Instant FACT = Instant.parse("2026-12-10T11:59:00Z");
  private static final CausalChain CHAIN = CausalChain.of(2, "auto-1");

  @Test
  void storesTheChainOfTheRunAndReadsItBack() {
    ProcessRun run = withChain(RunSamples.activeRun(), CHAIN);

    Map<String, AttributeValue> item = RunItem.of(WORKSPACE, run, STORED);

    assertEquals("2", item.get("chainDepth").n());
    assertEquals("auto-1", item.get("automationId").s());
    assertEquals(CHAIN, RunItem.toRun(item).chain());
  }

  @Test
  void readsARunStoredBeforeTheChainAsAPersonRun() {
    Map<String, AttributeValue> item = new HashMap<>(
        RunItem.of(WORKSPACE, RunSamples.activeRun(), STORED));
    item.remove("chainDepth");

    assertEquals(CausalChain.person(), RunItem.toRun(item).chain());
  }

  @Test
  void stampsEveryFactWithTheChainOfTheRun() {
    Map<String, AttributeValue> item = pauseEvent(CHAIN);

    assertEquals("2", item.get("chainDepth").n());
    assertEquals("auto-1", item.get("automationId").s());
    assertEquals(2, dev.processplatform.outbox.OutboxItem.eventOf(item)
        .orElseThrow().chainDepth());
  }

  @Test
  void aPersonFactHasDepthZeroAndNoAutomation() {
    Map<String, AttributeValue> item = pauseEvent(CausalChain.person());

    assertEquals("0", item.get("chainDepth").n());
    assertFalse(item.containsKey("automationId"));
  }

  private static Map<String, AttributeValue> pauseEvent(CausalChain chain) {
    Occurrence occurrence = new Occurrence("w-1", "r-1", "p-ana", "k-pause",
        FACT.toString());
    return OutboxItem.of(WORKSPACE,
        new PauseRequested(occurrence, Optional.empty()), "e-1", STORED,
        new OutboxItem.Lineage(RunSamples.context(ANA, "k-pause"), chain), FACT,
        OutboxItem.changeOf(RunSamples.activeRun()));
  }

  private static ProcessRun withChain(ProcessRun run, CausalChain chain) {
    return new ProcessRun(run.id(), run.workspace(), run.card(), run.board(),
        run.process(), run.processName(), run.binding(), run.milestones(),
        run.trigger(), run.cardAssignee(), run.startedBy(), run.startedAt(),
        run.lifecycle(), run.activations(), run.incidents(), run.steps(),
        run.pending(), run.closing(), run.revision(), run.parent(), chain);
  }
}
