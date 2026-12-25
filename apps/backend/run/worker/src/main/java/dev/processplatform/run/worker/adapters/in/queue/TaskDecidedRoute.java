package dev.processplatform.run.worker.adapters.in.queue;

import dev.processplatform.run.core.application.service.DeliverDecision;
import dev.processplatform.run.core.domain.model.ActivationId;
import dev.processplatform.run.core.domain.model.Decision;
import dev.processplatform.run.core.domain.model.DecisionVerdict;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.TaskId;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;

/**
 * A decisão de uma tarefa ({@code task.decided.v1}, ADR 0040): vai ao
 * workflow como o update {@code decide}, com o {@code eventId} como id, pelo
 * {@code DeliverDecision} do {@code run-core}; a recusa do motor sai como
 * {@code run.decision-rejected.v1}.
 */
@ApplicationScoped
public class TaskDecidedRoute implements InboxRoute {

  private final DeliverDecision deliverDecision;

  public TaskDecidedRoute(DeliverDecision deliverDecision) {
    this.deliverDecision = deliverDecision;
  }

  @Override
  public String type() {
    return "task.decided.v1";
  }

  @Override
  public Uni<String> deliver(InboxMessage message) {
    MessageBody body = new MessageBody(message.body());
    Decision decision = new Decision(new TaskId(body.text("taskId")),
        new ActivationId(body.text("activationId")), body.text("step"),
        actionOf(body.text("action")), body.texts("exits"),
        body.values("values"), body.optionalText("note"),
        body.optionalText("exception"), message.context().actor(),
        body.texts("uncheckedFields"));
    return deliverDecision
        .execute(new DeliverDecision.Command(
            new WorkspaceId(message.workspaceId()),
            new RunId(body.text("runId")), decision, message.context()))
        .map(verdict -> switch (verdict) {
          case DecisionVerdict.Accepted accepted ->
            HandledMessage.delivered(true);
          case DecisionVerdict.Rejected rejected ->
            HandledMessage.refused(rejected.reason().value());
        });
  }

  private static Decision.Action actionOf(String value) {
    for (Decision.Action action : Decision.Action.values()) {
      if (action.value().equals(value)) {
        return action;
      }
    }
    throw new MalformedMessage("Ação desconhecida: " + value);
  }
}
