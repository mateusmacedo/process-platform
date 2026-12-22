package dev.processplatform.run.core.application.service;

import java.time.Clock;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import dev.processplatform.run.core.RunError;
import dev.processplatform.run.core.domain.model.Actor;
import dev.processplatform.run.core.domain.model.CommandRequest;
import dev.processplatform.run.core.domain.model.MigrationAnalysis;
import dev.processplatform.run.core.domain.model.MigrationAnalysisId;
import dev.processplatform.run.core.domain.model.MigrationBatch;
import dev.processplatform.run.core.domain.model.MigrationBatchId;
import dev.processplatform.run.core.domain.model.MigrationError;
import dev.processplatform.run.core.domain.model.MigrationPlan;
import dev.processplatform.run.core.domain.model.MigrationPlanId;
import dev.processplatform.run.core.domain.model.MigrationRecord;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.RunMigrationVerdict;
import dev.processplatform.run.core.domain.model.RunPermission;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.Grants;
import dev.processplatform.run.core.domain.port.out.MigrationAnalyses;
import dev.processplatform.run.core.domain.port.out.MigrationBatches;
import dev.processplatform.run.core.domain.port.out.MigrationPlans;
import dev.processplatform.run.core.domain.port.out.MigrationRecords;
import dev.processplatform.run.core.domain.port.out.MigrationRequests;
import io.smallrye.mutiny.Multi;
import io.smallrye.mutiny.Uni;

/**
 * Cria o lote com as execuções migráveis segundo a análise, numa transação:
 * o cabeçalho, um registro por execução e o comando das primeiras que cabem no
 * limite em voo. Os demais itens entram depois, quando um termina. A mesma
 * chave e as mesmas execuções devolvem o lote gravado.
 */
public final class StartMigrationBatch {

  private final Grants grants;
  private final MigrationPlans plans;
  private final MigrationAnalyses analyses;
  private final MigrationBatches batches;
  private final MigrationRecords records;
  private final MigrationRequests requests;
  private final Clock clock;

  public StartMigrationBatch(Grants grants, MigrationPlans plans,
      MigrationAnalyses analyses, MigrationBatches batches,
      MigrationRecords records, MigrationRequests requests, Clock clock) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.plans = Objects.requireNonNull(plans, "plans");
    this.analyses = Objects.requireNonNull(analyses, "analyses");
    this.batches = Objects.requireNonNull(batches, "batches");
    this.records = Objects.requireNonNull(records, "records");
    this.requests = Objects.requireNonNull(requests, "requests");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  /**
   * O pedido do lote: as execuções, os limites e a análise em que elas são
   * migráveis.
   */
  public record Request(MigrationAnalysisId analysis, List<RunId> runs,
      Optional<Integer> maxItems, Optional<Integer> maxInFlight) {
    public Request {
      Objects.requireNonNull(analysis, "analysis");
      runs = List.copyOf(runs);
      Objects.requireNonNull(maxItems, "maxItems");
      Objects.requireNonNull(maxInFlight, "maxInFlight");
    }
  }

  public Uni<MigrationBatch> execute(WorkspaceId workspace,
      MigrationPlanId planId, Request request, CommandRequest command) {
    return MigrationAccess.actorWith(grants, workspace, RunPermission.MIGRATE)
        .flatMap(actor -> plans.find(workspace, planId).flatMap(found -> {
          if (found.isEmpty()) {
            return Uni.createFrom().failure(RunError.notFound(
                "O plano de migração não foi encontrado."));
          }
          MigrationBatchId batchId = MigrationIds.batch(workspace, planId,
              command.key());
          return batches.find(workspace, batchId).flatMap(existing -> {
            if (existing.isPresent()) {
              return replay(existing.get(), request.runs());
            }
            return create(workspace, found.get(), batchId, request, actor,
                command);
          });
        }));
  }

  private Uni<MigrationBatch> create(WorkspaceId workspace, MigrationPlan plan,
      MigrationBatchId batchId, Request request, Actor actor,
      CommandRequest command) {
    return analyses.find(workspace, request.analysis()).flatMap(found -> {
      if (found.isEmpty() || !found.get().plan().equals(plan.id())) {
        return Uni.createFrom().failure(RunError.notFound(
            "A análise não foi encontrada neste plano."));
      }
      MigrationAnalysis analysis = found.get();
      if (analysis.status() != MigrationAnalysis.Status.DONE) {
        return Uni.createFrom().failure(MigrationError.analysisStale(
            "A análise ainda não terminou."));
      }
      if (request.runs().isEmpty()) {
        return Uni.createFrom().failure(MigrationError.invalidInput(
            "O lote precisa de ao menos uma execução."));
      }
      try {
        requireMigratable(analysis, request.runs());
        int maxItems = request.maxItems()
            .orElse(MigrationBatch.DEFAULT_MAX_ITEMS);
        int maxInFlight = request.maxInFlight()
            .orElse(MigrationBatch.DEFAULT_MAX_IN_FLIGHT);
        MigrationBatch batch = MigrationBatch.create(batchId, plan.id(),
            analysis.id(), request.runs(), maxItems, maxInFlight, actor,
            clock.instant());
        return requireNoMigration(workspace, plan.id(), request.runs())
            .flatMap(ignored -> requests.startBatch(workspace, batch,
                recordsFor(batch, analysis, actor), sending(batch),
                command.by(actor))
                .replaceWith(batch));
      } catch (RuntimeException refused) {
        return Uni.createFrom().failure(refused);
      }
    });
  }

  private static Uni<MigrationBatch> replay(MigrationBatch existing,
      List<RunId> runs) {
    if (!existing.runs().equals(runs)) {
      return Uni.createFrom().failure(RunError.idempotencyKeyReused(
          "A chave de idempotência já foi usada em outro pedido."));
    }
    return Uni.createFrom().item(existing);
  }

  private static void requireMigratable(MigrationAnalysis analysis,
      List<RunId> runs) {
    for (RunId run : runs) {
      Optional<MigrationAnalysis.Entry> entry = analysis.entries().stream()
          .filter(candidate -> candidate.run().equals(run)).findFirst();
      if (entry.isEmpty()
          || !(entry.get()
              .verdict() instanceof RunMigrationVerdict.Migratable)) {
        throw RunError.runNotMigratable("A execução " + run.value()
            + " não é migrável segundo a análise.");
      }
    }
  }

  private Uni<Void> requireNoMigration(WorkspaceId workspace,
      MigrationPlanId plan, List<RunId> runs) {
    return Multi.createFrom().iterable(runs)
        .onItem().transformToUniAndConcatenate(run -> records.find(workspace,
            plan, run).map(found -> {
              if (found.isPresent()) {
                throw RunError.migrationInProgress(
                    "A execução " + run.value() + " já tem uma migração.");
              }
              return found;
            }))
        .collect().asList()
        .replaceWithVoid();
  }

  /**
   * WHY: só os itens que saem agora têm registro; os demais ficam sem registro
   * até o avanço do lote enfileirá-los, para contar em voo só o que foi enviado.
   */
  private static List<MigrationRecord> recordsFor(MigrationBatch batch,
      MigrationAnalysis analysis, Actor actor) {
    return sending(batch).stream().map(run -> MigrationRecord.request(
        batch.plan(), Optional.of(batch.id()), run,
        MigrationIds.newRun(batch.id(), run), false, actor,
        batch.requestedAt(), analysis.entryOf(run)
            .map(MigrationAnalysis.Entry::analysedRevision)))
        .toList();
  }

  private static List<RunId> sending(MigrationBatch batch) {
    return batch.runs().subList(0, Math.min(batch.maxInFlight(),
        batch.runs().size()));
  }
}
