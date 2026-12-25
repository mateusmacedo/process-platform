package dev.processplatform.run.worker.adapters.in.queue;

import dev.processplatform.run.core.application.service.RecordRunStart;
import dev.processplatform.run.core.domain.model.BindingRef;
import dev.processplatform.run.core.domain.model.BoardId;
import dev.processplatform.run.core.domain.model.CardId;
import dev.processplatform.run.core.domain.model.PersonId;
import dev.processplatform.run.core.domain.model.ProcessRef;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.StartRequest;
import dev.processplatform.run.core.domain.model.Trigger;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;

/**
 * O pedido de início do {@code board} ({@code run.start-requested.v1},
 * ADR 0040): grava a execução na projeção e inicia o workflow, pelo
 * {@code RecordRunStart}; a reentrega completa o início, sem outro workflow.
 * O responsável do cartão ({@code cardAssignee}) pode faltar.
 */
@ApplicationScoped
public class StartRequestedRoute implements InboxRoute {

  private final RecordRunStart recordRunStart;

  public StartRequestedRoute(RecordRunStart recordRunStart) {
    this.recordRunStart = recordRunStart;
  }

  @Override
  public String type() {
    return "run.start-requested.v1";
  }

  @Override
  public Uni<String> deliver(InboxMessage message) {
    return recordRunStart
        .execute(new RecordRunStart.Command(requestOf(message),
            message.context()))
        .map(run -> "lifecycle=" + run.lifecycle().value());
  }

  private static StartRequest requestOf(InboxMessage message) {
    MessageBody body = new MessageBody(message.body());
    return new StartRequest(new WorkspaceId(message.workspaceId()),
        new RunId(body.text("runId")), new CardId(body.text("cardId")),
        new BoardId(body.text("boardId")),
        new BindingRef(body.text("bindingKey"), body.integer("bindingVersion")),
        new ProcessRef(body.text("processId"), body.integer("processVersion")),
        body.texts("milestones"), triggerOf(body.text("trigger")),
        body.optionalText("cardAssignee").map(PersonId::new),
        message.context().chain());
  }

  private static Trigger triggerOf(String value) {
    for (Trigger trigger : Trigger.values()) {
      if (trigger.value().equals(value)) {
        return trigger;
      }
    }
    throw new MalformedMessage("Gatilho desconhecido: " + value);
  }
}
