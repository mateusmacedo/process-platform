package dev.processplatform.run.adapters.in.rest;

import java.util.List;
import java.util.Map;

import dev.processplatform.run.core.application.service.MigrationBatchView;
import dev.processplatform.run.core.domain.model.CardId;
import dev.processplatform.run.core.domain.model.MigrationAnalysis;
import dev.processplatform.run.core.domain.model.MigrationBatch;
import dev.processplatform.run.core.domain.model.MigrationBlock;
import dev.processplatform.run.core.domain.model.MigrationPlan;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.RunMigrationVerdict;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Os corpos e as respostas das rotas de migração. */
final class MigrationBodies {

  private MigrationBodies() {
  }

  record PlanBody(@NotBlank String processId, @Min(1) int fromVersion,
      @Min(1) int toVersion, Map<String, String> nodeMap) {
  }

  record PlanPatchBody(@NotNull Map<String, String> nodeMap) {
  }

  record BatchBody(@NotBlank String analysisId,
      @NotNull @Size(min = 1,
          max = MigrationBatch.ABSOLUTE_MAX_ITEMS) List<@NotBlank String> runIds,
      @Min(1) @Max(MigrationBatch.ABSOLUTE_MAX_ITEMS) Integer maxItems,
      @Min(1) @Max(MigrationBatch.ABSOLUTE_MAX_IN_FLIGHT) Integer maxInFlight) {
  }

  record PlanResponse(String id, String processId, int fromVersion,
      int toVersion, Map<String, String> nodeMap, long revision) {

    static PlanResponse of(MigrationPlan plan) {
      return new PlanResponse(plan.id().value(), plan.from().processId(),
          plan.from().version(), plan.to().version(), plan.nodeMap(),
          plan.revision().value());
    }
  }

  record AnalysisResponse(String id, String planId, String status,
      List<EntryResponse> entries, String note) {

    static AnalysisResponse of(MigrationAnalysis analysis) {
      return new AnalysisResponse(analysis.id().value(),
          analysis.plan().value(), analysis.status().name(),
          analysis.entries().stream().map(EntryResponse::of).toList(),
          analysis.note().orElse(null));
    }
  }

  record EntryResponse(String runId, String verdict, List<String> reasons,
      String cardId, String stepRef) {

    static EntryResponse of(MigrationAnalysis.Entry entry) {
      String cardId = entry.card().map(CardId::value).orElse(null);
      String stepRef = entry.stepRef().orElse(null);
      if (entry
          .verdict() instanceof RunMigrationVerdict.Migratable migratable) {
        return new EntryResponse(entry.run().value(), "migratable",
            migratable.warnings(), cardId, stepRef);
      }
      RunMigrationVerdict.NotMigratable refused = (RunMigrationVerdict.NotMigratable) entry
          .verdict();
      return new EntryResponse(entry.run().value(), "not_migratable",
          refused.blocks().stream().map(MigrationBlock::code).toList(),
          cardId, stepRef);
    }
  }

  record BatchResponse(String id, String planId, String analysisId,
      boolean cancelled, List<ItemResponse> items, ReportResponse report) {

    static BatchResponse of(MigrationBatchView view) {
      MigrationBatch batch = view.batch();
      return new BatchResponse(batch.id().value(), batch.plan().value(),
          batch.analysis().value(), batch.cancelled(),
          view.items().stream().map(ItemResponse::of).toList(),
          ReportResponse.of(view.report()));
    }
  }

  record ItemResponse(String runId, String status, String reason,
      String newRunId) {

    static ItemResponse of(MigrationBatchView.Item item) {
      return new ItemResponse(item.run().value(), item.status().name(),
          item.reason().orElse(null),
          item.newRun().map(RunId::value).orElse(null));
    }
  }

  record ReportResponse(int done, int failed, int cancelled, int pending,
      int inProgress) {

    static ReportResponse of(MigrationBatch.Report report) {
      return new ReportResponse(report.done(), report.failed(),
          report.cancelled(), report.pending(), report.inProgress());
    }
  }
}
