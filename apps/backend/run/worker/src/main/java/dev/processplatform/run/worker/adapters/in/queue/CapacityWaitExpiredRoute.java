package dev.processplatform.run.worker.adapters.in.queue;

import dev.processplatform.run.core.application.service.ReportCapacityExpiry;
import dev.processplatform.run.core.domain.model.CapacityExpiry;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;

/**
 * O vencimento da espera por vaga que o {@code board} publicou
 * ({@code card.capacity-wait-expired.v1}, ADR 0042 e ADR 0043): vai ao
 * workflow como sinal, pelo {@code ReportCapacityExpiry} do
 * {@code run-core}, e o marco que esperava vira incidente.
 */
@ApplicationScoped
public class CapacityWaitExpiredRoute implements InboxRoute {

  private final ReportCapacityExpiry reportCapacityExpiry;

  public CapacityWaitExpiredRoute(ReportCapacityExpiry reportCapacityExpiry) {
    this.reportCapacityExpiry = reportCapacityExpiry;
  }

  @Override
  public String type() {
    return "card.capacity-wait-expired.v1";
  }

  @Override
  public Uni<String> deliver(InboxMessage message) {
    MessageBody body = new MessageBody(message.body());
    String milestone = body.text("milestone");
    return reportCapacityExpiry
        .execute(new ReportCapacityExpiry.Command(
            new WorkspaceId(message.workspaceId()),
            new RunId(body.text("runId")),
            new CapacityExpiry(milestone, body.text("columnId")),
            message.context()))
        .map(delivered -> HandledMessage.ofMilestone(delivered, milestone));
  }
}
