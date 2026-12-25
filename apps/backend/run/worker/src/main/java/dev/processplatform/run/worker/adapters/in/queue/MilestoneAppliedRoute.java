package dev.processplatform.run.worker.adapters.in.queue;

import dev.processplatform.run.core.application.service.ConfirmMilestone;
import dev.processplatform.run.core.domain.model.MilestoneResult;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;

/**
 * A resposta do {@code board} ao pedido de marco
 * ({@code card.milestone-applied.v1}, ADR 0040): vai ao workflow como sinal,
 * pelo {@code ConfirmMilestone} do {@code run-core}, e o processo segue só
 * depois dela.
 */
@ApplicationScoped
public class MilestoneAppliedRoute implements InboxRoute {

  private final ConfirmMilestone confirmMilestone;

  public MilestoneAppliedRoute(ConfirmMilestone confirmMilestone) {
    this.confirmMilestone = confirmMilestone;
  }

  @Override
  public String type() {
    return "card.milestone-applied.v1";
  }

  @Override
  public Uni<String> deliver(InboxMessage message) {
    MessageBody body = new MessageBody(message.body());
    MilestoneResult result = new MilestoneResult(body.text("milestone"),
        resultOf(body.text("result")), body.text("columnId"),
        body.optionalText("reason"));
    return confirmMilestone
        .execute(new ConfirmMilestone.Command(
            new WorkspaceId(message.workspaceId()),
            new RunId(body.text("runId")), result, message.context()))
        .map(delivered -> HandledMessage.ofMilestone(delivered,
            result.milestone()));
  }

  private static MilestoneResult.Result resultOf(String value) {
    for (MilestoneResult.Result result : MilestoneResult.Result.values()) {
      if (result.value().equals(value)) {
        return result;
      }
    }
    throw new MalformedMessage("Resultado do marco desconhecido: " + value);
  }
}
