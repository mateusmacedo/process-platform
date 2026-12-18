package dev.playground.run.worker.adapters.in.queue;

import dev.playground.run.core.application.service.RecordRunStart;
import dev.playground.run.core.domain.model.BindingRef;
import dev.playground.run.core.domain.model.BoardId;
import dev.playground.run.core.domain.model.CardId;
import dev.playground.run.core.domain.model.PersonId;
import dev.playground.run.core.domain.model.ProcessRef;
import dev.playground.run.core.domain.model.RunId;
import dev.playground.run.core.domain.model.StartRequest;
import dev.playground.run.core.domain.model.Trigger;
import dev.playground.run.core.domain.model.WorkspaceId;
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
  public Uni<Void> deliver(InboxMessage message) {
    return recordRunStart
        .execute(new RecordRunStart.Command(requestOf(message),
            message.context()))
        .replaceWithVoid();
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
