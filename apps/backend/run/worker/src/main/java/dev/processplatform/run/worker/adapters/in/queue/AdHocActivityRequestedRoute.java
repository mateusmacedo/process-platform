package dev.processplatform.run.worker.adapters.in.queue;

import java.util.List;

import dev.processplatform.run.core.application.service.DeliverAdHocActivity;
import dev.processplatform.run.core.domain.model.AdHocCommand;
import dev.processplatform.run.core.domain.model.IdempotencyKey;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.TaskCandidate;
import dev.processplatform.run.core.domain.model.TaskCandidates;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;

/**
 * A tarefa avulsa que a API do {@code run} gravou
 * ({@code run.ad-hoc-activity-requested.v1}, comando interno, ADR 0043): vai
 * ao workflow como o update {@code openAdHocActivity}, com o identificador do
 * pedido como id, pelo {@code DeliverAdHocActivity} do {@code run-core}; a
 * recusa do motor sai como {@code run.ad-hoc-activity-rejected.v1}.
 */
@ApplicationScoped
public class AdHocActivityRequestedRoute implements InboxRoute {

  private final DeliverAdHocActivity deliverAdHocActivity;

  public AdHocActivityRequestedRoute(
      DeliverAdHocActivity deliverAdHocActivity) {
    this.deliverAdHocActivity = deliverAdHocActivity;
  }

  @Override
  public String type() {
    return "run.ad-hoc-activity-requested.v1";
  }

  @Override
  public Uni<String> deliver(InboxMessage message) {
    MessageBody body = new MessageBody(message.body());
    AdHocCommand asked = new AdHocCommand.Open(
        new IdempotencyKey(body.text("requestId")), body.text("name"),
        body.optionalText("instructions"), body.optionalInstant("dueAt"),
        new TaskCandidates(candidatesOf(body)));
    return deliverAdHocActivity
        .execute(new DeliverAdHocActivity.Command(
            new WorkspaceId(message.workspaceId()),
            new RunId(body.text("runId")), asked, message.context()))
        .map(HandledMessage::ofAdHoc);
  }

  private static List<TaskCandidate> candidatesOf(MessageBody body) {
    return body.objects("candidates").stream()
        .map(candidate -> new TaskCandidate(
            kindOf(candidate.text("kind")), candidate.text("id")))
        .toList();
  }

  private static TaskCandidate.Kind kindOf(String value) {
    try {
      return TaskCandidate.Kind.of(value);
    } catch (IllegalArgumentException unknown) {
      throw new MalformedMessage("O candidato tem uma forma desconhecida");
    }
  }
}
