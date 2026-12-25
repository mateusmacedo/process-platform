package dev.processplatform.run.worker.adapters.in.queue;

import java.util.Objects;

import dev.processplatform.run.core.application.service.ForwardIntervention;
import dev.processplatform.run.core.domain.model.Intervention;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/**
 * O pedido de cancelar, pausar ou retomar que a API do {@code run} gravou
 * (comandos internos, ADR 0040): vai ao motor pelo
 * {@code ForwardIntervention} do {@code run-core}, só enquanto a execução
 * ainda o espera. O resultado volta pelo workflow.
 */
public final class InterventionRequestedRoute implements InboxRoute {

  private final String type;
  private final Intervention.Kind kind;
  private final ForwardIntervention forwardIntervention;

  InterventionRequestedRoute(String type, Intervention.Kind kind,
      ForwardIntervention forwardIntervention) {
    this.type = Objects.requireNonNull(type, "type");
    this.kind = Objects.requireNonNull(kind, "kind");
    this.forwardIntervention = Objects.requireNonNull(forwardIntervention,
        "forwardIntervention");
  }

  @Override
  public String type() {
    return type;
  }

  @Override
  public Uni<String> deliver(InboxMessage message) {
    MessageBody body = new MessageBody(message.body());
    return forwardIntervention
        .execute(new ForwardIntervention.Command(
            new WorkspaceId(message.workspaceId()),
            new RunId(body.text("runId")), kind, message.context()))
        .map(HandledMessage::delivered);
  }
}
