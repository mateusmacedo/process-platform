package dev.processplatform.run.persistence;

import java.util.List;
import java.util.Optional;
import dev.processplatform.run.core.application.service.MigrationBatchView;
import dev.processplatform.run.core.domain.model.MigrationBatch;
import dev.processplatform.run.core.domain.model.MigrationBatch.BatchItemStatus;
import dev.processplatform.run.core.domain.model.RunId;

/** A forma em JSON dos itens e do resumo de um lote, para o recibo. */
record MigrationViewImage(List<Item> items, Report report) {

  record Item(String run, String status, String reason, String newRun) {
  }

  record Report(int done, int failed, int cancelled, int pending,
      int inProgress, List<Failure> failures) {
  }

  record Failure(String run, String reason) {
  }

  static MigrationViewImage of(MigrationBatchView view) {
    List<Item> items = view.items().stream()
        .map(item -> new Item(item.run().value(), item.status().name(),
            item.reason().orElse(null),
            item.newRun().map(RunId::value).orElse(null)))
        .toList();
    MigrationBatch.Report summary = view.report();
    List<Failure> failures = summary.failures().stream()
        .map(failure -> new Failure(failure.run().value(), failure.reason()))
        .toList();
    return new MigrationViewImage(items,
        new Report(summary.done(), summary.failed(), summary.cancelled(),
            summary.pending(), summary.inProgress(), failures));
  }

  MigrationBatchView toView(MigrationBatch batch) {
    List<MigrationBatchView.Item> restored = items.stream()
        .map(item -> new MigrationBatchView.Item(new RunId(item.run()),
            BatchItemStatus.valueOf(item.status()),
            Optional.ofNullable(item.reason()),
            Optional.ofNullable(item.newRun()).map(RunId::new)))
        .toList();
    List<MigrationBatch.Failure> failures = report.failures().stream()
        .map(failure -> new MigrationBatch.Failure(new RunId(failure.run()),
            failure.reason()))
        .toList();
    return new MigrationBatchView(batch, restored,
        new MigrationBatch.Report(report.done(), report.failed(),
            report.cancelled(), report.pending(), report.inProgress(),
            failures));
  }
}
