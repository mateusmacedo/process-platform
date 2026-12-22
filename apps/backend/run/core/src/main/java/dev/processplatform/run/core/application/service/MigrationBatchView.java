package dev.processplatform.run.core.application.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import dev.processplatform.run.core.domain.model.MigrationBatch;
import dev.processplatform.run.core.domain.model.MigrationBatch.BatchItemStatus;
import dev.processplatform.run.core.domain.model.MigrationBatch.Failure;
import dev.processplatform.run.core.domain.model.MigrationBatch.Report;
import dev.processplatform.run.core.domain.model.RunId;

/**
 * O lote com o estado de cada item, lido dos registros de migração, e o
 * relatório que sai dele.
 */
public record MigrationBatchView(MigrationBatch batch, List<Item> items,
    Report report) {

  public record Item(RunId run, BatchItemStatus status,
      Optional<String> reason, Optional<RunId> newRun) {

    public Item(RunId run, BatchItemStatus status, Optional<String> reason) {
      this(run, status, reason, Optional.empty());
    }

    public Item {
      Objects.requireNonNull(run, "run");
      Objects.requireNonNull(status, "status");
      Objects.requireNonNull(reason, "reason");
    }
  }

  public MigrationBatchView {
    items = List.copyOf(items);
    Objects.requireNonNull(report, "report");
  }

  static MigrationBatchView of(MigrationBatch batch, List<Item> items) {
    int done = 0;
    int failed = 0;
    int cancelled = 0;
    int pending = 0;
    int inProgress = 0;
    List<Failure> failures = new ArrayList<>();
    for (Item item : items) {
      switch (item.status()) {
        case DONE -> done++;
        case FAILED -> {
          failed++;
          failures.add(new Failure(item.run(), item.reason().orElse("")));
        }
        case CANCELLED -> cancelled++;
        case PENDING -> pending++;
        case IN_PROGRESS -> inProgress++;
      }
    }
    return new MigrationBatchView(batch, items, new Report(done, failed,
        cancelled, pending, inProgress, failures));
  }
}
