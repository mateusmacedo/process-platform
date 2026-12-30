package dev.processplatform.run.worker.adapters.in.queue;

import dev.processplatform.run.core.application.service.DeliverResolution;
import dev.processplatform.run.core.domain.model.ActivationId;
import dev.processplatform.run.core.domain.model.IncidentId;
import dev.processplatform.run.core.domain.model.Resolution;
import dev.processplatform.run.core.domain.model.ResolutionKind;
import dev.processplatform.run.core.domain.model.ResolutionRequest;
import dev.processplatform.run.core.domain.model.ResolutionVerdict;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.TaskAssignee;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * A resolução de incidente que a API do {@code run} gravou
 * ({@code run.incident-resolution-requested.v1}, comando interno, ADR 0043):
 * vai ao workflow como o update {@code resolveIncident}, com o
 * {@code eventId} como id, pelo {@code DeliverResolution} do
 * {@code run-core}; a recusa do motor sai como
 * {@code run.incident-resolution-rejected.v1}.
 */
@ApplicationScoped
public class IncidentResolutionRequestedRoute implements InboxRoute {

  private final DeliverResolution deliverResolution;

  public IncidentResolutionRequestedRoute(
      DeliverResolution deliverResolution) {
    this.deliverResolution = deliverResolution;
  }

  @Override
  public String type() {
    return "run.incident-resolution-requested.v1";
  }

  @Override
  public Uni<String> deliver(InboxMessage message) {
    MessageBody body = new MessageBody(message.body());
    ResolutionKind kind = ResolutionKind.fromValue(body.text("kind"))
        .orElseThrow(() -> new MalformedMessage(
            "Resolução desconhecida: " + body.text("kind")));
    ResolutionRequest request = new ResolutionRequest(kind,
        body.optionalText("exit"), body.values("values"), assigneeOf(body),
        body.optionalText("note"));
    Resolution resolution = new Resolution(
        new IncidentId(body.text("incidentId")),
        new ActivationId(body.text("activationId")), request,
        uncheckedOf(body));
    return deliverResolution
        .execute(new DeliverResolution.Command(
            new WorkspaceId(message.workspaceId()),
            new RunId(body.text("runId")), resolution, message.context()))
        .map(verdict -> switch (verdict) {
          case ResolutionVerdict.Accepted accepted ->
            HandledMessage.delivered(true);
          case ResolutionVerdict.Rejected rejected ->
            HandledMessage.refused(rejected.reason().value());
        });
  }

  /**
   * O que passou sem resposta da API e o que passou por exceção, sem repetir; a
   * justificativa fica na mensagem.
   */
  private static List<String> uncheckedOf(MessageBody body) {
    Stream<String> unanswered = body.texts("notChecked").stream();
    Stream<String> overridden = body.object("override").stream()
        .flatMap(override -> override.texts("fields").stream());
    return Stream.concat(unanswered, overridden).distinct().toList();
  }

  /** O responsável da reatribuição; sem ele, a de qualquer membro. */
  private static Optional<TaskAssignee> assigneeOf(MessageBody body) {
    return body.object("assignee").map(assignee -> new TaskAssignee(
        kindOf(assignee.text("kind")), assignee.text("id")));
  }

  private static TaskAssignee.Kind kindOf(String value) {
    for (TaskAssignee.Kind kind : TaskAssignee.Kind.values()) {
      if (kind.value().equals(value)) {
        return kind;
      }
    }
    throw new MalformedMessage("Responsável desconhecido: " + value);
  }
}
