package dev.processplatform.run.persistence;

import static dev.processplatform.run.persistence.RunSamples.WORKSPACE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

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

  private static ResumeEntry entryWith(List<BoundaryDue> dues) {
    return new ResumeEntry("t1", "token-1", 2, List.of(), Map.of(), Map.of(),
        StepAssignee.CARD_ASSIGNEE, null, null, Map.of(), List.of(), dues);
  }

  @Test
  void keepsTheArmedBoundariesOfTheRun() {
    List<ArmedBoundary> armed = List.of(BY_TIME, OF_THE_BLOCK);
    Authorship bySystem = new Authorship(WORKSPACE, Actor.system(),
        new IdempotencyKey("evt-1"), MockedDynamo.NOW);
    ProcessRun run = RunSamples.activeRun()
        .project(new BoundariesArmed(armed), bySystem).state();

    ProcessRun stored = RunItem
        .toRun(RunItem.of(WORKSPACE, run, RunSamples.STORED));

    assertEquals(armed, stored.boundaries());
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
        new BoundaryDue("lembrete", null));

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
    BoundaryFiring firing = new BoundaryFiring(DUE_AT,
        DUE_AT.minusSeconds(3600), DUE_AT.plusMillis(120));
    RunFact fired = new RunFact.BoundaryTriggered(
        RunSamples.occurrence("system", "r-1/boundary-expired-1"), "aprovar",
        "Aprovar", DEADLINE, true, firing, 0);
    Map<String, AttributeValue> item = OutboxItem.of(WORKSPACE, fired,
        "evt-1", RunSamples.STORED,
        new OutboxItem.Lineage(
            RunSamples.context(Actor.system(), "r-1/boundary-expired-1"),
            CausalChain.person()),
        MockedDynamo.NOW,
        new ChangeLog.Entry(OutboxItem.RESOURCE_TYPE, ChangeLog.Scope.NONE));

    JsonNode message = dev.processplatform.outbox.OutboxItem.eventOf(item)
        .flatMap(OutboxEvent::message).orElseThrow();

    assertEquals(List.of(),
        new ContractSchemas().refusals("run.boundary-triggered.v1", message));
  }
}
