package dev.processplatform.run.worker.adapters.in.queue;

import dev.processplatform.run.core.application.service.DeliverAdHocActivity;
import dev.processplatform.run.core.domain.model.ActivationId;
import dev.processplatform.run.core.domain.model.AdHocCommand;
import dev.processplatform.run.core.domain.model.IdempotencyKey;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;

/**
 * O cancelamento de uma tarefa avulsa que a API do {@code run} gravou
 * ({@code run.ad-hoc-activity-cancel-requested.v1}, comando interno, ADR
 * 0043): vai ao workflow como o update {@code cancelAdHocActivity}, no caminho
 * do {@link AdHocActivityRequestedRoute}.
 */
@ApplicationScoped
public class AdHocActivityCancelRequestedRoute implements InboxRoute {

  private final DeliverAdHocActivity deliverAdHocActivity;

  public AdHocActivityCancelRequestedRoute(
      DeliverAdHocActivity deliverAdHocActivity) {
    this.deliverAdHocActivity = deliverAdHocActivity;
  }

  @Override
  public String type() {
    return "run.ad-hoc-activity-cancel-requested.v1";
  }

  @Override
  public Uni<String> deliver(InboxMessage message) {
    MessageBody body = new MessageBody(message.body());
    AdHocCommand asked = new AdHocCommand.Cancel(
        new IdempotencyKey(body.text("requestId")),
        new ActivationId(body.text("activationId")));
    return deliverAdHocActivity
        .execute(new DeliverAdHocActivity.Command(
            new WorkspaceId(message.workspaceId()),
            new RunId(body.text("runId")), asked, message.context()))
        .map(HandledMessage::ofAdHoc);
  }
}
