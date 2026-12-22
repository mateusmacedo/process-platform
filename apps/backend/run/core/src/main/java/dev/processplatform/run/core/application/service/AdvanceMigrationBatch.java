package dev.processplatform.run.core.application.service;

import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import dev.processplatform.run.core.RunError;
import dev.processplatform.run.core.domain.model.Actor;
import dev.processplatform.run.core.domain.model.CommandContext;
import dev.processplatform.run.core.domain.model.IdempotencyKey;
import dev.processplatform.run.core.domain.model.MigrationAnalysis;
import dev.processplatform.run.core.domain.model.MigrationBatch;
import dev.processplatform.run.core.domain.model.MigrationBatchId;
import dev.processplatform.run.core.domain.model.MigrationRecord;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.MigrationAnalyses;
import dev.processplatform.run.core.domain.port.out.MigrationBatches;
import dev.processplatform.run.core.domain.port.out.MigrationRecords;
import dev.processplatform.run.core.domain.port.out.MigrationRequests;
import io.smallrye.mutiny.Multi;
import io.smallrye.mutiny.Uni;

/**
 * Enfileira os próximos itens de um lote quando um termina, respeitando o
 * limite de itens em curso.
 *
 * <p>
 * WHY: o cabeçalho do lote não é regravado a cada item; o estado de cada item
 * é o seu registro. Um item em voo é qualquer registro ainda não terminado,
 * inclusive o {@code REQUESTED} que já mandou o comando. Os itens novos saem
 * na ordem de {@code batch.runs()}, e o registro de cada um só entra se a
 * chave não existir: dois avanços simultâneos colidem nas mesmas chaves e um
 * deles falha, em vez de passar do limite.
 *
 * <p>
 * NOTE: depois de {@link #MAX_ATTEMPTS} tentativas a falha sobe para a fila,
 * que reentrega a mensagem que pediu o avanço.
 */
public final class AdvanceMigrationBatch {

  static final int MAX_ATTEMPTS = 3;
  static final String CAUSE_PREFIX = "migration-batch:";

  private final MigrationBatches batches;
  private final MigrationRecords records;
  private final MigrationAnalyses analyses;
  private final MigrationRequests requests;
  private final Clock clock;

  public AdvanceMigrationBatch(MigrationBatches batches,
      MigrationRecords records, MigrationAnalyses analyses,
      MigrationRequests requests, Clock clock) {
    this.batches = Objects.requireNonNull(batches, "batches");
    this.records = Objects.requireNonNull(records, "records");
    this.analyses = Objects.requireNonNull(analyses, "analyses");
    this.requests = Objects.requireNonNull(requests, "requests");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  public Uni<Void> execute(WorkspaceId workspace, MigrationBatchId id,
      String correlationId) {
    return attempt(workspace, id, correlationId, 1);
  }

  private Uni<Void> attempt(WorkspaceId workspace, MigrationBatchId id,
      String correlationId, int number) {
    return once(workspace, id, correlationId)
        .onFailure().recoverWithUni(failure -> number < MAX_ATTEMPTS
            ? attempt(workspace, id, correlationId, number + 1)
            : Uni.createFrom().failure(failure));
  }

  private Uni<Void> once(WorkspaceId workspace, MigrationBatchId id,
      String correlationId) {
    return batches.find(workspace, id).flatMap(found -> {
      if (found.isEmpty() || found.get().cancelled()) {
        return Uni.createFrom().voidItem();
      }
      MigrationBatch batch = found.get();
      return recordsOf(workspace, batch).flatMap(current -> {
        List<RunId> next = nextRuns(batch, current);
        if (next.isEmpty()) {
          return Uni.createFrom().voidItem();
        }
        return analyses.find(workspace, batch.analysis())
            .flatMap(analysis -> enqueue(workspace, batch, analysis, next,
                correlationId));
      });
    });
  }

  private Uni<List<Optional<MigrationRecord>>> recordsOf(WorkspaceId workspace,
      MigrationBatch batch) {
    return Multi.createFrom().iterable(batch.runs())
        .onItem().transformToUniAndConcatenate(run -> records.find(workspace,
            batch.plan(), run))
        .collect().asList();
  }

  /** Os próximos itens sem registro, em ordem, até o espaço livre do lote. */
  private static List<RunId> nextRuns(MigrationBatch batch,
      List<Optional<MigrationRecord>> current) {
    int inFlight = 0;
    List<RunId> missing = new ArrayList<>();
    for (int index = 0; index < batch.runs().size(); index++) {
      Optional<MigrationRecord> migrationRecord = current.get(index);
      if (migrationRecord.isEmpty()) {
        missing.add(batch.runs().get(index));
      } else if (!migrationRecord.get().stage().terminal()) {
        inFlight++;
      }
    }
    int free = Math.max(0, batch.maxInFlight() - inFlight);
    return missing.subList(0, Math.min(free, missing.size()));
  }

  private Uni<Void> enqueue(WorkspaceId workspace, MigrationBatch batch,
      Optional<MigrationAnalysis> analysis, List<RunId> next,
      String correlationId) {
    if (analysis.isEmpty()) {
      return Uni.createFrom().failure(RunError.notFound(
          "A análise do lote não foi encontrada."));
    }
    List<MigrationRecord> rows = new ArrayList<>();
    for (RunId run : next) {
      rows.add(MigrationRecord.request(batch.plan(), Optional.of(batch.id()),
          run, MigrationIds.newRun(batch.id(), run), false,
          batch.requestedBy(), clock.instant(),
          analysis.get().entryOf(run).map(
              MigrationAnalysis.Entry::analysedRevision)));
    }
    return requests.enqueueBatchItems(workspace, rows, next,
        context(batch, correlationId));
  }

  private static CommandContext context(MigrationBatch batch,
      String correlationId) {
    IdempotencyKey cause = new IdempotencyKey(CAUSE_PREFIX + batch.id().value()
        + ":advance");
    return new CommandContext(Actor.system(), cause, cause.value(),
        correlationId);
  }
}
