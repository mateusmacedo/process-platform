package dev.processplatform.run.persistence;

import static dev.processplatform.run.persistence.RunSamples.STARTED;
import static dev.processplatform.run.persistence.RunSamples.WORKSPACE;
import static dev.processplatform.run.persistence.RunSamples.activeRun;
import static dev.processplatform.run.persistence.RunSamples.revised;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.process.graph.domain.model.ResumeEntry;
import dev.processplatform.process.graph.domain.model.RunStepData;
import dev.processplatform.run.core.domain.model.ActivationId;
import dev.processplatform.run.core.domain.model.Actor;
import dev.processplatform.run.core.domain.model.Authorship;
import dev.processplatform.run.core.domain.model.CardId;
import dev.processplatform.run.core.domain.model.EngineState;
import dev.processplatform.run.core.domain.model.IdempotencyKey;
import dev.processplatform.run.core.domain.model.MigrationAnalysis;
import dev.processplatform.run.core.domain.model.MigrationAnalysisId;
import dev.processplatform.run.core.domain.model.MigrationBatch;
import dev.processplatform.run.core.domain.model.MigrationBatchId;
import dev.processplatform.run.core.domain.model.MigrationBlock;
import dev.processplatform.run.core.domain.model.MigrationPlan;
import dev.processplatform.run.core.domain.model.MigrationPlanId;
import dev.processplatform.run.core.domain.model.MigrationRecord;
import dev.processplatform.run.core.domain.model.MigrationStage;
import dev.processplatform.run.core.domain.model.OpenMigration;
import dev.processplatform.run.core.domain.model.ProcessRef;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.Revision;
import dev.processplatform.run.core.domain.model.RunFact;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.RunMigrationVerdict;
import dev.processplatform.run.core.domain.model.TaskId;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.PutItemRequest;

class MigrationItemsTest {

  private static final Instant AT = Instant.parse("2026-12-19T10:00:00Z");
  private static final MigrationPlanId PLAN = new MigrationPlanId("plan-1");
  private static final RunId OLD = new RunId("r-1");
  private static final RunId NEW = new RunId("r-2");
  private static final ObjectMapper JSON = new ObjectMapper();

  private static Authorship by(String key) {
    return new Authorship(WORKSPACE, Actor.system(), new IdempotencyKey(key),
        STARTED);
  }

  private static ResumeEntry resume() {
    return new ResumeEntry("aprovar", "act-1", 2, List.of("sim"),
        Map.of("aprovar", new RunStepData(Map.of("nota", "ok"), "sim",
            "anotado", Map.of())),
        Map.of("aprovar", 1), null, AT, "aprovado",
        Map.of("aprovar", List.of("nota")));
  }

  private static MigrationRecord migrationRecord(Optional<ResumeEntry> resume) {
    return new MigrationRecord(PLAN,
        Optional.of(new MigrationBatchId("lote-1")),
        OLD, NEW, MigrationStage.PREPARED, resume, true, Actor.system(),
        Optional.of("Migrar para a versão 2"), new Revision(3), AT, AT);
  }

  @Test
  void readsBackAPlanWithItsNodeMapAndRevision() {
    MigrationPlan plan = new MigrationPlan(PLAN, WORKSPACE,
        new ProcessRef("processo", 1), new ProcessRef("processo", 2),
        Map.of("n1", "n1b", "n2", "n2b"), new Revision(4), Actor.system(), AT);

    assertEquals(plan, MigrationItems.planOf(
        MigrationItems.planImage(WORKSPACE, plan)));
  }

  @Test
  void readsBackARecordWithItsResumeEntryAndRevision() {
    MigrationRecord migrationRecord = migrationRecord(Optional.of(resume()));

    assertEquals(migrationRecord, MigrationItems.recordOf(
        MigrationItems.recordImage(WORKSPACE, migrationRecord)));
  }

  @Test
  void readsBackTheRowsWithAListAndAFileThatARunCarries() {
    Map<String, Object> file = Map.of("fileId", "f-1", "taskId", "t-1",
        "name", "contrato.pdf", "mediaType", "application/pdf", "size", 100);
    List<Object> rows = List.of(Map.of("apelidos",
        List.of("Ana", "Aninha"), "contrato", file));
    ResumeEntry entry = new ResumeEntry("aprovar", "act-1", 2, List.of("sim"),
        Map.of("aprovar", new RunStepData(Map.of("socios", rows), "sim",
            "anotado", Map.of())),
        Map.of("aprovar", 1), null, AT, "aprovado",
        Map.of("aprovar", List.of("socios")));
    MigrationRecord carried = migrationRecord(Optional.of(entry));

    assertEquals(carried, MigrationItems.recordOf(
        MigrationItems.recordImage(WORKSPACE, carried)));
  }

  @Test
  void anOpenRecordCarriesTheOpenIndexKeysAndATerminalOneDoesNot() {
    MigrationRecord open = new MigrationRecord(PLAN, Optional.empty(), OLD,
        NEW, MigrationStage.REQUESTED, Optional.empty(), false,
        Actor.system(), Optional.empty(), Revision.unsaved(), AT, AT);
    MigrationRecord done = new MigrationRecord(PLAN, Optional.empty(), OLD,
        NEW, MigrationStage.DONE, Optional.empty(), false,
        Actor.system(), Optional.empty(), Revision.unsaved(), AT, AT);

    assertEquals(MigrationItems.OPEN_PARTITION,
        MigrationItems.recordImage(WORKSPACE, open)
            .get(MigrationItems.OPEN_PARTITION_KEY).s());
    assertFalse(MigrationItems.recordImage(WORKSPACE, done)
        .containsKey(MigrationItems.OPEN_PARTITION_KEY));
  }

  @Test
  void readsBackTheWorkspaceOfAnOpenRecord() {
    MigrationRecord open = new MigrationRecord(PLAN, Optional.empty(), OLD,
        NEW, MigrationStage.REQUESTED, Optional.empty(), false,
        Actor.system(), Optional.empty(), Revision.unsaved(), AT, AT);

    assertEquals(new OpenMigration(WORKSPACE, open), MigrationItems.openOf(
        MigrationItems.recordImage(WORKSPACE, open)));
  }

  @Test
  void readsBackARecordWithoutResumeEntryOrReason() {
    MigrationRecord migrationRecord = new MigrationRecord(PLAN,
        Optional.empty(), OLD,
        NEW, MigrationStage.REQUESTED, Optional.empty(), false,
        Actor.system(), Optional.empty(), Revision.unsaved(), AT, AT);

    assertEquals(migrationRecord, MigrationItems.recordOf(
        MigrationItems.recordImage(WORKSPACE, migrationRecord)));
  }

  @Test
  void readsBackABatchHeaderWithItsRunsLimitsAndCancellation() {
    MigrationBatch batch = new MigrationBatch(new MigrationBatchId("lote-1"),
        PLAN, new MigrationAnalysisId("an-1"), List.of(OLD, NEW),
        MigrationBatch.DEFAULT_MAX_ITEMS,
        MigrationBatch.DEFAULT_MAX_IN_FLIGHT, Actor.system(), true,
        new Revision(3), AT);

    assertEquals(batch, MigrationItems.batchOf(
        MigrationItems.batchImage(WORKSPACE, batch)));
  }

  @Test
  void readsBackAnAnalysisWithItsEntriesAndVerdicts() {
    MigrationAnalysis analysis = new MigrationAnalysis(
        new MigrationAnalysisId("analise-1"), PLAN,
        MigrationAnalysis.Status.DONE,
        List.of(new MigrationAnalysis.Entry(OLD, new Revision(3),
            new RunMigrationVerdict.Migratable(resume(),
                List.of("aviso"), List.of(new TaskId("r-1.act-1")))),
            new MigrationAnalysis.Entry(NEW, new Revision(5),
                new RunMigrationVerdict.NotMigratable(
                    List.of(MigrationBlock.INCIDENT_OPEN)))),
        new Revision(2), AT);
    List<Map<String, AttributeValue>> items = new ArrayList<>();
    items.add(MigrationItems.analysisImage(WORKSPACE, analysis));
    for (MigrationAnalysis.Entry entry : analysis.entries()) {
      items.add(MigrationItems.entryImage(WORKSPACE,
          analysis.id(), entry));
    }

    assertEquals(Optional.of(analysis), MigrationItems.analysisOf(items));
  }

  @Test
  void anAnalysisWithoutItsHeaderIsNotFound() {
    List<Map<String, AttributeValue>> items = List.of(
        MigrationItems.entryImage(WORKSPACE, new MigrationAnalysisId("a-1"),
            new MigrationAnalysis.Entry(OLD, new Revision(1),
                new RunMigrationVerdict.NotMigratable(List.of()))));

    assertEquals(Optional.empty(), MigrationItems.analysisOf(items));
  }

  @Test
  void readsBackAPendingMigrationAndTheMigratedRunWithItsLink() {
    ProcessRun paused = activeRun()
        .reconcile(new EngineState.Paused(), by("evt-paused")).state();
    ProcessRun migrating = paused.requestMigration(by("k-migrate")).state();
    ProcessRun migrated = migrating.closeMigrated(NEW, 2,
        new ActivationId("act-1"), Actor.system(), "mig-1", by("evt-mig"))
        .state();

    assertEquals(revised(migrating, new Revision(5)), RunItem.toRun(
        RunItem.of(WORKSPACE, migrating, new Revision(5))));
    assertEquals(revised(migrated, new Revision(5)), RunItem.toRun(
        RunItem.of(WORKSPACE, migrated, new Revision(5))));
    assertEquals(Optional.of(NEW), RunItem.toRun(
        RunItem.of(WORKSPACE, migrated, new Revision(5))).migratedTo());
  }

  @Test
  void theLinkOfAnUnmigratedRunStaysEmpty() {
    ProcessRun run = activeRun();

    ProcessRun read = RunItem
        .toRun(RunItem.of(WORKSPACE, run, new Revision(5)));

    assertEquals(Optional.empty(), read.migratedFrom());
    assertEquals(Optional.empty(), read.migratedTo());
  }

  @Test
  void aConditionalWriteOverRevisionZeroRequiresTheItemToBeAbsent() {
    PutItemRequest request = MigrationWrites.over("tabela",
        MigrationItems.planImage(WORKSPACE, plan(new Revision(0))), 0);

    assertEquals("attribute_not_exists(pk)", request.conditionExpression());
    assertTrue(request.expressionAttributeValues().isEmpty());
  }

  @Test
  void aConditionalWriteChecksThePreviousRevisionOfTheItem() {
    PutItemRequest request = MigrationWrites.over("tabela",
        MigrationItems.planImage(WORKSPACE, plan(new Revision(4))), 4);

    assertEquals("#revision = :revision", request.conditionExpression());
    assertEquals("3",
        request.expressionAttributeValues().get(":revision").n());
    assertFalse(request.item().isEmpty());
  }

  @Test
  void theMigratedFactCarriesEveryFieldTheSchemaRequires() throws Exception {
    RunFact.RunMigrated fact = new RunFact.RunMigrated(
        by("evt-mig").occurrence(OLD.value()), NEW.value(), "processo", 1, 2,
        "c-1", "b-1", "act-1", "p-ana", "mig-1");

    JsonNode body = JSON.readTree(EventBodies.of(fact));

    for (String field : List.of("runId", "migratedTo", "processId",
        "fromVersion", "toVersion", "cardId", "boardId", "activationId",
        "requestedBy", "migrationId")) {
      assertTrue(body.has(field), field);
    }
    assertEquals("run.migrated.v1", fact.type());
  }

  private static MigrationPlan plan(Revision revision) {
    return new MigrationPlan(PLAN, WORKSPACE, new ProcessRef("processo", 1),
        new ProcessRef("processo", 2), Map.of("n1", "n1b"), revision,
        Actor.system(), AT);
  }

  @Test
  void readsBackTheCardAndTheStepOfAnEntryAndTreatsAnOldEntryWithoutThemAsEmpty() {
    MigrationAnalysis.Entry withWait = new MigrationAnalysis.Entry(OLD,
        new Revision(3), new RunMigrationVerdict.NotMigratable(List.of()),
        Optional.of(new CardId("c-1")), Optional.of("aprovar"));
    Map<String, AttributeValue> image = MigrationItems.entryImage(WORKSPACE,
        new MigrationAnalysisId("analise-1"), withWait);
    assertEquals(withWait, readEntry(image));

    Map<String, AttributeValue> old = new HashMap<>(image);
    old.remove("cardId");
    old.remove("stepRef");
    assertEquals(Optional.empty(), readEntry(old).card());
    assertEquals(Optional.empty(), readEntry(old).stepRef());
  }

  private static MigrationAnalysis.Entry readEntry(
      Map<String, AttributeValue> entry) {
    MigrationAnalysis analysis = new MigrationAnalysis(
        new MigrationAnalysisId("analise-1"), PLAN,
        MigrationAnalysis.Status.DONE, List.of(), Optional.empty(),
        new Revision(1), Instant.parse("2026-12-19T12:00:00Z"));
    List<Map<String, AttributeValue>> items = new ArrayList<>();
    items.add(MigrationItems.analysisImage(WORKSPACE, analysis));
    items.add(entry);
    return MigrationItems.analysisOf(items).orElseThrow().entries().get(0);
  }
}
