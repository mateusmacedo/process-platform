package dev.processplatform.run.core.application.service;

import java.util.ArrayList;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;

import dev.processplatform.run.core.domain.model.MigrationBatchId;
import dev.processplatform.run.core.domain.model.MigrationRecord;
import dev.processplatform.run.core.domain.model.OpenMigration;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.MigrationRecords;
import io.smallrye.mutiny.Multi;
import io.smallrye.mutiny.Uni;

/**
 * Avança as migrações paradas: cada registro aberto que não mudou há mais
 * tempo que o período de sossego recebe um passo do condutor. Os que falham
 * são contados e seguem na próxima rodada.
 *
 * <p>
 * WHY: o período de sossego deixa a mensagem que está em voo terminar antes
 * de o reconciliador tocar no mesmo registro; a escrita condicional garante o
 * resto.
 */
public final class ReconcileMigrations {

  static final String CORRELATION = "migration-reconciliation";

  /**
   * Quantos registros abertos foram vistos, avançados e falharam nesta rodada.
   */
  public record Report(int checked, int advanced, int failed,
      List<WorkspaceId> closed) {

    public Report {
      closed = List.copyOf(closed);
    }

    public Report(int checked, int advanced, int failed) {
      this(checked, advanced, failed, List.of());
    }
  }

  private final MigrationRecords records;
  private final MigrationConductor conductor;
  private final AdvanceMigrationBatch batchAdvance;
  private final Clock clock;
  private final Duration quietPeriod;

  public ReconcileMigrations(MigrationRecords records,
      MigrationConductor conductor, AdvanceMigrationBatch batchAdvance,
      Clock clock, Duration quietPeriod) {
    this.records = Objects.requireNonNull(records, "records");
    this.conductor = Objects.requireNonNull(conductor, "conductor");
    this.batchAdvance = Objects.requireNonNull(batchAdvance, "batchAdvance");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.quietPeriod = Objects.requireNonNull(quietPeriod, "quietPeriod");
  }

  public Uni<Report> execute() {
    return records.listOpen().flatMap(open -> {
      List<OpenMigration> quiet = open.stream()
          .filter(this::quiet)
          .toList();
      List<WorkspaceId> closed = new ArrayList<>();
      return advanceAll(quiet, 0, 0, closed)
          .flatMap(result -> advanceBatches(open)
              .replaceWith(new Report(open.size(), result[0], result[1],
                  closed)));
    });
  }

  /**
   * NOTE: cada lote com registro aberto é reavançado, para enfileirar o item
   * que uma entrega anterior deixou de mandar. A falha de um lote não conta no
   * relatório: a próxima rodada tenta de novo.
   */
  private Uni<Void> advanceBatches(List<OpenMigration> open) {
    List<BatchRef> batches = open.stream()
        .filter(item -> item.migrationRecord().batch().isPresent())
        .map(item -> new BatchRef(item.workspace(),
            item.migrationRecord().batch().get()))
        .distinct()
        .toList();
    return Multi.createFrom().iterable(batches)
        .onItem().transformToUniAndConcatenate(batch -> batchAdvance
            .execute(batch.workspace(), batch.id(), CORRELATION)
            .replaceWith(Boolean.TRUE)
            .onFailure().recoverWithItem(Boolean.FALSE))
        .collect().asList()
        .replaceWithVoid();
  }

  private record BatchRef(WorkspaceId workspace, MigrationBatchId id) {
  }

  private boolean quiet(OpenMigration open) {
    Instant cutoff = clock.instant().minus(quietPeriod);
    return open.migrationRecord().updatedAt().isBefore(cutoff);
  }

  private Uni<int[]> advanceAll(List<OpenMigration> pending, int advanced,
      int failed, List<WorkspaceId> closed) {
    if (pending.isEmpty()) {
      return Uni.createFrom().item(new int[]{advanced, failed});
    }
    return advanceOne(pending.get(0), closed).flatMap(outcome -> advanceAll(
        pending.subList(1, pending.size()),
        advanced + (outcome == Outcome.ADVANCED ? 1 : 0),
        failed + (outcome == Outcome.FAILED ? 1 : 0), closed));
  }

  private Uni<Outcome> advanceOne(OpenMigration open,
      List<WorkspaceId> closed) {
    MigrationRecord migrationRecord = open.migrationRecord();
    MigrationConductor.Step step = new MigrationConductor.Step(open.workspace(),
        migrationRecord.plan(), migrationRecord.run(), CORRELATION);
    return conductor.advance(step)
        .invoke(after -> {
          if (after.failedByWorkspaceDeletion()) {
            closed.add(open.workspace());
          }
        })
        .map(after -> after.stage() == migrationRecord.stage()
            ? Outcome.WAITING
            : Outcome.ADVANCED)
        .onFailure().recoverWithItem(Outcome.FAILED);
  }

  private enum Outcome {
    ADVANCED,
    WAITING,
    FAILED
  }
}
