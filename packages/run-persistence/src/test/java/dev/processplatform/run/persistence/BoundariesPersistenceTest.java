package dev.processplatform.run.persistence;

import static dev.processplatform.run.persistence.RunSamples.WORKSPACE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

import dev.processplatform.outbox.ChangeLog;
import dev.processplatform.outbox.ContractSchemas;
import dev.processplatform.outbox.OutboxEvent;
import dev.processplatform.process.graph.domain.model.ResumeEntry;
import dev.processplatform.process.graph.domain.model.ResumeEntry.BoundaryDue;
import dev.processplatform.process.graph.domain.model.StepAssignee;
import dev.processplatform.run.core.domain.model.ActivationId;
import dev.processplatform.run.core.domain.model.Actor;
import dev.processplatform.run.core.domain.model.ArmedBoundary;
import dev.processplatform.run.core.domain.model.Authorship;
import dev.processplatform.run.core.domain.model.BoundaryCycle;
import dev.processplatform.run.core.domain.model.BoundaryFiring;
import dev.processplatform.run.core.domain.model.BoundaryRef;
import dev.processplatform.run.core.domain.model.CausalChain;
import dev.processplatform.run.core.domain.model.IdempotencyKey;
import dev.processplatform.run.core.domain.model.InterpreterEffect.BoundariesArmed;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.RunFact;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

/**
 * Os eventos de borda na tabela: os armados na execução, os vencimentos na
 * entrada da migração e o disparo como mensagem que passa no esquema dela.
 */
class BoundariesPersistenceTest {

  private static final Instant DUE_AT = Instant.parse("2026-12-24T12:00:00Z");
  private static final BoundaryRef DEADLINE = new BoundaryRef("prazo",
      "Prazo esgotado", "timer");
  private static final ArmedBoundary BY_TIME = new ArmedBoundary("aprovar",
      Optional.of(new ActivationId("token-2")), DEADLINE, true,
      Optional.of(DUE_AT));
  private static final ArmedBoundary OF_THE_BLOCK = new ArmedBoundary("sub",
      Optional.empty(), new BoundaryRef("aviso", "Aviso", "message"), false,
      Optional.empty());

  private static final ArmedBoundary OF_A_CYCLE = new ArmedBoundary("aprovar",
      Optional.of(new ActivationId("token-2")),
      new BoundaryRef("lembrete", "Lembrete", "timer"), false,
      Optional.of(DUE_AT), Optional.of(
          new BoundaryCycle("R5/PT1H", 2, DUE_AT.minusSeconds(7_200))));

  private static ProcessRun armedWith(ArmedBoundary... armed) {
    Authorship bySystem = new Authorship(WORKSPACE, Actor.system(),
        new IdempotencyKey("evt-1"), MockedDynamo.NOW);
    return RunSamples.activeRun()
        .project(new BoundariesArmed(List.of(armed)), bySystem).state();
  }

  /** O disparo como a mensagem que sai da tabela. */
  private static JsonNode messageOf(BoundaryFiring firing,
      boolean interrupting) {
    RunFact fired = new RunFact.BoundaryTriggered(
        RunSamples.occurrence("system", "r-1/boundary-expired-1"), "aprovar",
        "Aprovar", DEADLINE, interrupting, firing, 0);
    Map<String, AttributeValue> item = OutboxItem.of(WORKSPACE, fired,
        "evt-1", RunSamples.STORED,
        new OutboxItem.Lineage(
            RunSamples.context(Actor.system(), "r-1/boundary-expired-1"),
            CausalChain.person()),
        MockedDynamo.NOW,
        new ChangeLog.Entry(OutboxItem.RESOURCE_TYPE, ChangeLog.Scope.NONE));
    return dev.processplatform.outbox.OutboxItem.eventOf(item)
        .flatMap(OutboxEvent::message).orElseThrow();
  }

  private static ResumeEntry entryWith(List<BoundaryDue> dues) {
    return new ResumeEntry("t1", "token-1", 2, List.of(), Map.of(), Map.of(),
        StepAssignee.CARD_ASSIGNEE, null, null, Map.of(), List.of(), null,
        dues);
  }

  @Test
  void keepsTheArmedBoundariesOfTheRun() {
    ProcessRun run = armedWith(BY_TIME, OF_THE_BLOCK, OF_A_CYCLE);

    ProcessRun stored = RunItem
        .toRun(RunItem.of(WORKSPACE, run, RunSamples.STORED));

    assertEquals(List.of(BY_TIME, OF_THE_BLOCK, OF_A_CYCLE),
        stored.boundaries());
  }

  @Test
  void theBoundaryThatDoesNotRepeatIsWrittenAsBefore() {
    Map<String, AttributeValue> item = RunItem.of(WORKSPACE,
        armedWith(BY_TIME, OF_THE_BLOCK), RunSamples.STORED);

    assertFalse(item.get("boundaries").s().contains("cycle"));
  }

  @Test
  void theRunWithoutArmedBoundaryHasNoneInTheItem() {
    Map<String, AttributeValue> item = RunItem.of(WORKSPACE,
        RunSamples.activeRun(), RunSamples.STORED);

    assertFalse(item.containsKey("boundaries"));
    assertEquals(List.of(), RunItem.toRun(item).boundaries());
  }

  @Test
  void theEntryOfTheMigratedRunKeepsTheDueInstantOfEachBoundary() {
    List<BoundaryDue> dues = List.of(new BoundaryDue("prazo", DUE_AT),
        new BoundaryDue("aviso", null), new BoundaryDue("lembrete", DUE_AT,
            OF_A_CYCLE.cycle().orElseThrow().timer()));

    assertEquals(dues, MigrationVerdicts
        .resumeOf(MigrationVerdicts.resume(entryWith(dues))).boundaryDues());
  }

  @Test
  void theEntryWrittenWithoutBoundariesHasNoDueInstant() {
    String written = MigrationVerdicts.resume(entryWith(List.of()));

    assertFalse(written.contains("boundaryDues"));
    assertEquals(List.of(),
        MigrationVerdicts.resumeOf(written).boundaryDues());
  }

  @Test
  void theFiringLeavesAsAMessageThatFitsItsSchema() {
    JsonNode message = messageOf(new BoundaryFiring(DUE_AT,
        DUE_AT.minusSeconds(3600), DUE_AT.plusMillis(120)), true);

    assertEquals(List.of(),
        new ContractSchemas().refusals("run.boundary-triggered.v1", message));
    assertTrue(message.findPath("occurrence").isMissingNode());
  }

  @Test
  void theOccurrenceOfTheCycleLeavesInTheMessageAndFitsTheSchema() {
    JsonNode message = messageOf(new BoundaryFiring(DUE_AT,
        DUE_AT.minusSeconds(3600), DUE_AT, Optional.of(2)), false);

    assertEquals(List.of(),
        new ContractSchemas().refusals("run.boundary-triggered.v1", message));
    assertEquals(2, message.findPath("occurrence").asInt());
  }
}
