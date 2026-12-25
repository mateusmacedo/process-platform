package dev.processplatform.run.worker.adapters.in.queue;

import dev.processplatform.run.core.application.service.AnalyzeMigrationPlan;
import dev.processplatform.run.core.domain.model.MigrationAnalysisId;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;

/**
 * O comando interno {@code run.analysis-requested.v1}: analisa as execuções
 * abertas do processo de origem e grava o relatório da análise. O corpo traz
 * o plano e a análise, que são a chave do relatório.
 */
@ApplicationScoped
public class RunAnalysisRequestedRoute implements InboxRoute {

  private final AnalyzeMigrationPlan analyze;

  public RunAnalysisRequestedRoute(AnalyzeMigrationPlan analyze) {
    this.analyze = analyze;
  }

  @Override
  public String type() {
    return "run.analysis-requested.v1";
  }

  @Override
  public Uni<String> deliver(InboxMessage message) {
    MessageBody body = new MessageBody(message.body());
    return analyze.execute(new WorkspaceId(message.workspaceId()),
        new MigrationAnalysisId(body.text("analysisId")),
        message.context().correlationId())
        .map(analysis -> "analysisId=" + analysis.id().value() + " status="
            + analysis.status() + " runs=" + analysis.entries().size());
  }
}
