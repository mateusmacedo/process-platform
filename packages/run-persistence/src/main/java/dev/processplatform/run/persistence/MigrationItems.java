package dev.processplatform.run.persistence;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import dev.processplatform.run.core.domain.model.CardId;
import dev.processplatform.run.core.domain.model.MigrationAnalysis;
import dev.processplatform.run.core.domain.model.MigrationAnalysis.Entry;
import dev.processplatform.run.core.domain.model.MigrationAnalysis.Status;
import dev.processplatform.run.core.domain.model.MigrationAnalysisId;
import dev.processplatform.run.core.domain.model.MigrationBatch;
import dev.processplatform.run.core.domain.model.MigrationBatchId;
import dev.processplatform.run.core.domain.model.MigrationPlan;
import dev.processplatform.run.core.domain.model.MigrationPlanId;
import dev.processplatform.run.core.domain.model.MigrationRecord;
import dev.processplatform.run.core.domain.model.MigrationStage;
import dev.processplatform.run.core.domain.model.OpenMigration;
import dev.processplatform.run.core.domain.model.ProcessRef;
import dev.processplatform.run.core.domain.model.Revision;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

/**
 * NOTE: os itens dos registros de migração na tabela do serviço, em partições
 * de migração ({@code WS#<ws>#MIGRATION#...}). O plano e os registros de um
 * plano dividem a partição do plano; o lote e a análise têm partição própria.
 * A análise grava o cabeçalho e uma entrada por execução, para o item não
 * passar do teto de 400 KB.
 */
final class MigrationItems {

  static final String PLAN_SORT_KEY = "PLAN";
  static final String BATCH_SORT_KEY = "BATCH";
  static final String ANALYSIS_SORT_KEY = "ANALYSIS";
  static final String RECORD_PREFIX = "RECORD#";
  static final String ENTRY_PREFIX = "ENTRY#";
  /**
   * NOTE: os registros não terminados entram no índice esparso gsi4, numa
   * partição só, para o reconciliador listar todos os planos sem índice novo.
   */
  static final String OPEN_INDEX = "gsi4";
  static final String OPEN_PARTITION = "MIGRATIONS#OPEN";
  static final String OPEN_PARTITION_KEY = "gsi4pk";
  static final String OPEN_SORT_KEY = "gsi4sk";

  private static final String PLAN_ID = "planId";
  private static final String WORKSPACE = "workspaceId";
  private static final String REVISION = "revision";
  private static final String FROM_PROCESS = "fromProcessId";
  private static final String FROM_VERSION = "fromVersion";
  private static final String TO_PROCESS = "toProcessId";
  private static final String TO_VERSION = "toVersion";
  private static final String NODE_MAP = "nodeMap";
  private static final String AUTHOR = "author";
  private static final String SAVED_AT = "savedAt";
  private static final String BATCH_ID = "batchId";
  private static final String RUNS = "runs";
  private static final String CANCELLED = "cancelled";
  private static final String MAX_ITEMS = "maxItems";
  private static final String MAX_IN_FLIGHT = "maxInFlight";
  private static final String RUN = "runId";
  private static final String NEW_RUN = "newRunId";
  private static final String BATCH = "batch";
  private static final String STAGE = "stage";
  private static final String RESUME = "resume";
  private static final String PAUSED_BY_MIGRATION = "pausedByMigration";
  private static final String REQUESTED_BY = "requestedBy";
  private static final String REASON = "reason";
  private static final String REQUESTED_AT = "requestedAt";
  private static final String UPDATED_AT = "updatedAt";
  private static final String ANALYSIS_ID = "analysisId";
  private static final String STATUS = "status";
  private static final String AT = "at";
  private static final String ANALYSED_REVISION = "analysedRevision";
  private static final String RUN_REVISION = "runRevision";
  private static final String VERDICT = "verdict";

  private MigrationItems() {
  }

  /** O mapa de nós do plano, como objeto JSON. */
  record NodeMap(Map<String, String> nodes) {
  }

  /** As execuções do lote, como objeto JSON. */
  record BatchRuns(List<String> runs) {
  }

  static String plans(WorkspaceId workspace, MigrationPlanId plan) {
    return "WS#" + workspace.value() + "#MIGRATION#" + plan.value();
  }

  static String batches(WorkspaceId workspace, MigrationBatchId batch) {
    return "WS#" + workspace.value() + "#MIGRATION#BATCH#" + batch.value();
  }

  static String analyses(WorkspaceId workspace, MigrationAnalysisId analysis) {
    return "WS#" + workspace.value() + "#MIGRATION#ANALYSIS#"
        + analysis.value();
  }

  static String recordSortKey(RunId run) {
    return RECORD_PREFIX + run.value();
  }

  static String entrySortKey(RunId run) {
    return ENTRY_PREFIX + run.value();
  }

  static Map<String, AttributeValue> planImage(WorkspaceId workspace,
      MigrationPlan plan) {
    Map<String, AttributeValue> image = new HashMap<>(
        RunTable.keyOf(plans(workspace, plan.id()), PLAN_SORT_KEY));
    image.put(PLAN_ID, RunTable.text(plan.id().value()));
    image.put(WORKSPACE, RunTable.text(workspace.value()));
    image.put(FROM_PROCESS, RunTable.text(plan.from().processId()));
    image.put(FROM_VERSION, RunTable.number(plan.from().version()));
    image.put(TO_PROCESS, RunTable.text(plan.to().processId()));
    image.put(TO_VERSION, RunTable.number(plan.to().version()));
    image.put(NODE_MAP,
        RunTable.text(JsonText.write(new NodeMap(plan.nodeMap()))));
    image.put(AUTHOR, RunTable.text(plan.author().value()));
    image.put(SAVED_AT, RunTable.text(plan.savedAt().toString()));
    image.put(REVISION, RunTable.number(plan.revision().value()));
    return image;
  }

  static MigrationPlan planOf(Map<String, AttributeValue> item) {
    Map<String, String> nodeMap = JsonText.read(item.get(NODE_MAP).s(),
        NodeMap.class).nodes();
    return new MigrationPlan(new MigrationPlanId(item.get(PLAN_ID).s()),
        new WorkspaceId(item.get(WORKSPACE).s()),
        new ProcessRef(item.get(FROM_PROCESS).s(),
            integer(item, FROM_VERSION)),
        new ProcessRef(item.get(TO_PROCESS).s(), integer(item, TO_VERSION)),
        nodeMap, revisionOf(item), RunTable.actor(item.get(AUTHOR).s()),
        Instant.parse(item.get(SAVED_AT).s()));
  }

  static Map<String, AttributeValue> batchImage(WorkspaceId workspace,
      MigrationBatch batch) {
    Map<String, AttributeValue> image = new HashMap<>(
        RunTable.keyOf(batches(workspace, batch.id()), BATCH_SORT_KEY));
    image.put(BATCH_ID, RunTable.text(batch.id().value()));
    image.put(WORKSPACE, RunTable.text(workspace.value()));
    image.put(PLAN_ID, RunTable.text(batch.plan().value()));
    image.put(BATCH_ANALYSIS, RunTable.text(batch.analysis().value()));
    List<String> runs = new ArrayList<>();
    for (RunId run : batch.runs()) {
      runs.add(run.value());
    }
    image.put(RUNS, RunTable.text(JsonText.write(new BatchRuns(runs))));
    image.put(MAX_ITEMS, RunTable.number(batch.maxItems()));
    image.put(MAX_IN_FLIGHT, RunTable.number(batch.maxInFlight()));
    image.put(REQUESTED_BY, RunTable.text(batch.requestedBy().value()));
    image.put(CANCELLED,
        AttributeValue.builder().bool(batch.cancelled()).build());
    image.put(REQUESTED_AT, RunTable.text(batch.requestedAt().toString()));
    image.put(REVISION, RunTable.number(batch.revision().value()));
    return image;
  }

  static MigrationBatch batchOf(Map<String, AttributeValue> item) {
    List<RunId> runs = new ArrayList<>();
    for (String run : JsonText.read(item.get(RUNS).s(), BatchRuns.class)
        .runs()) {
      runs.add(new RunId(run));
    }
    return new MigrationBatch(new MigrationBatchId(item.get(BATCH_ID).s()),
        new MigrationPlanId(item.get(PLAN_ID).s()),
        new MigrationAnalysisId(item.get(BATCH_ANALYSIS).s()), runs,
        integer(item, MAX_ITEMS), integer(item, MAX_IN_FLIGHT),
        RunTable.actor(item.get(REQUESTED_BY).s()),
        item.get(CANCELLED).bool(), revisionOf(item),
        Instant.parse(item.get(REQUESTED_AT).s()));
  }

  static Map<String, AttributeValue> recordImage(WorkspaceId workspace,
      MigrationRecord migrationRecord) {
    Map<String, AttributeValue> image = new HashMap<>(
        RunTable.keyOf(plans(workspace, migrationRecord.plan()),
            recordSortKey(migrationRecord.run())));
    image.put(PLAN_ID, RunTable.text(migrationRecord.plan().value()));
    image.put(WORKSPACE, RunTable.text(workspace.value()));
    image.put(RUN, RunTable.text(migrationRecord.run().value()));
    image.put(NEW_RUN, RunTable.text(migrationRecord.newRun().value()));
    migrationRecord.batch().ifPresent(
        batch -> image.put(BATCH, RunTable.text(batch.value())));
    image.put(STAGE, RunTable.text(migrationRecord.stage().name()));
    migrationRecord.resume().ifPresent(resume -> image.put(RESUME,
        RunTable.text(MigrationVerdicts.resume(resume))));
    image.put(PAUSED_BY_MIGRATION,
        AttributeValue.builder().bool(migrationRecord.pausedByMigration())
            .build());
    image.put(REQUESTED_BY,
        RunTable.text(migrationRecord.requestedBy().value()));
    migrationRecord.reason().ifPresent(
        reason -> image.put(REASON, RunTable.text(reason)));
    image.put(REQUESTED_AT,
        RunTable.text(migrationRecord.requestedAt().toString()));
    image.put(UPDATED_AT,
        RunTable.text(migrationRecord.updatedAt().toString()));
    image.put(REVISION, RunTable.number(migrationRecord.revision().value()));
    migrationRecord.runRevision().ifPresent(revision -> image.put(RUN_REVISION,
        RunTable.number(revision.value())));
    migrationRecord.analysedRevision()
        .ifPresent(analysed -> image.put(ANALYSED_REVISION,
            RunTable.number(analysed.value())));
    if (open(migrationRecord)) {
      image.put(OPEN_PARTITION_KEY, RunTable.text(OPEN_PARTITION));
      image.put(OPEN_SORT_KEY,
          RunTable.text(RunTable.sortable(migrationRecord.updatedAt())
              + "#" + migrationRecord.plan().value() + "#"
              + migrationRecord.run().value()));
    }
    return image;
  }

  /** Não terminado, ou abortado com a pausa da migração ainda por desfazer. */
  private static boolean open(MigrationRecord migrationRecord) {
    return !migrationRecord.stage().terminal()
        || migrationRecord.stage() == MigrationStage.ABORTED
            && migrationRecord.pausedByMigration();
  }

  static OpenMigration openOf(Map<String, AttributeValue> item) {
    return new OpenMigration(new WorkspaceId(item.get(WORKSPACE).s()),
        recordOf(item));
  }

  static MigrationRecord recordOf(Map<String, AttributeValue> item) {
    return new MigrationRecord(
        new MigrationPlanId(item.get(PLAN_ID).s()),
        optionalText(item, BATCH).map(MigrationBatchId::new),
        new RunId(item.get(RUN).s()), new RunId(item.get(NEW_RUN).s()),
        RunTable.stored(MigrationStage.values(), MigrationStage::name,
            item.get(STAGE).s()),
        optionalText(item, RESUME).map(MigrationVerdicts::resumeOf),
        item.get(PAUSED_BY_MIGRATION).bool(),
        RunTable.actor(item.get(REQUESTED_BY).s()),
        optionalText(item, REASON), revisionOf(item),
        Instant.parse(item.get(REQUESTED_AT).s()),
        Instant.parse(item.get(UPDATED_AT).s()),
        item.containsKey(ANALYSED_REVISION)
            ? Optional.of(new Revision(
                Long.parseLong(item.get(ANALYSED_REVISION).n())))
            : Optional.empty(),
        item.containsKey(RUN_REVISION)
            ? Optional.of(new Revision(
                Long.parseLong(item.get(RUN_REVISION).n())))
            : Optional.empty());
  }

  private static final String ANALYSIS_NOTE = "note";
  private static final String CARD_ID = "cardId";
  private static final String STEP_REF = "stepRef";
  private static final String BATCH_ANALYSIS = "analysisRef";

  static Map<String, AttributeValue> analysisImage(WorkspaceId workspace,
      MigrationAnalysis analysis) {
    Map<String, AttributeValue> image = new HashMap<>(RunTable.keyOf(
        analyses(workspace, analysis.id()), ANALYSIS_SORT_KEY));
    image.put(ANALYSIS_ID, RunTable.text(analysis.id().value()));
    image.put(WORKSPACE, RunTable.text(workspace.value()));
    image.put(PLAN_ID, RunTable.text(analysis.plan().value()));
    image.put(STATUS, RunTable.text(analysis.status().name()));
    analysis.note().ifPresent(
        note -> image.put(ANALYSIS_NOTE, RunTable.text(note)));
    image.put(AT, RunTable.text(analysis.at().toString()));
    image.put(REVISION, RunTable.number(analysis.revision().value()));
    return image;
  }

  static Map<String, AttributeValue> entryImage(WorkspaceId workspace,
      MigrationAnalysisId analysis, Entry entry) {
    Map<String, AttributeValue> image = new HashMap<>(RunTable.keyOf(
        analyses(workspace, analysis), entrySortKey(entry.run())));
    image.put(RUN, RunTable.text(entry.run().value()));
    image.put(ANALYSED_REVISION,
        RunTable.number(entry.analysedRevision().value()));
    entry.card()
        .ifPresent(card -> image.put(CARD_ID, RunTable.text(card.value())));
    entry.stepRef().ifPresent(step -> image.put(STEP_REF, RunTable.text(step)));
    image.put(VERDICT,
        RunTable.text(MigrationVerdicts.verdict(entry.verdict())));
    return image;
  }

  /** O cabeçalho e as entradas que a consulta da partição devolveu. */
  static Optional<MigrationAnalysis> analysisOf(
      List<Map<String, AttributeValue>> items) {
    Optional<Map<String, AttributeValue>> header = items.stream()
        .filter(item -> ANALYSIS_SORT_KEY.equals(sortKey(item)))
        .findFirst();
    if (header.isEmpty()) {
      return Optional.empty();
    }
    List<Entry> entries = new ArrayList<>();
    for (Map<String, AttributeValue> item : items) {
      if (sortKey(item).startsWith(ENTRY_PREFIX)) {
        entries.add(new Entry(new RunId(item.get(RUN).s()),
            new Revision(Long.parseLong(item.get(ANALYSED_REVISION).n())),
            MigrationVerdicts.verdictOf(item.get(VERDICT).s()),
            optionalText(item, CARD_ID).map(CardId::new),
            optionalText(item, STEP_REF)));
      }
    }
    Map<String, AttributeValue> head = header.get();
    return Optional.of(new MigrationAnalysis(
        new MigrationAnalysisId(head.get(ANALYSIS_ID).s()),
        new MigrationPlanId(head.get(PLAN_ID).s()),
        RunTable.stored(Status.values(), Status::name, head.get(STATUS).s()),
        entries, optionalText(head, ANALYSIS_NOTE), revisionOf(head),
        Instant.parse(head.get(AT).s())));
  }

  private static String sortKey(Map<String, AttributeValue> item) {
    return item.get(RunTable.SORT_KEY).s();
  }

  private static Revision revisionOf(Map<String, AttributeValue> item) {
    return new Revision(Long.parseLong(item.get(REVISION).n()));
  }

  private static int integer(Map<String, AttributeValue> item, String name) {
    return Integer.parseInt(item.get(name).n());
  }

  private static Optional<String> optionalText(
      Map<String, AttributeValue> item, String name) {
    return Optional.ofNullable(item.get(name)).map(AttributeValue::s);
  }
}
