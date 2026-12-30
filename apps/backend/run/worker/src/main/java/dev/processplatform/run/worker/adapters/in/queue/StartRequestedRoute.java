package dev.processplatform.run.worker.adapters.in.queue;

import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.jboss.logging.Logger;

import dev.processplatform.outbox.LogContext;
import dev.processplatform.process.graph.domain.model.EventDefinition;
import dev.processplatform.process.graph.domain.model.StartPoint;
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
 * O responsável do cartão ({@code cardAssignee}) pode faltar, e o Início
 * ({@code start}) também: sem ele, vale o único sem gatilho do processo.
 *
 * <p>
 * NOTE: a linha leva o Início e a ocorrência, e nunca os valores do evento.
 */
@ApplicationScoped
public class StartRequestedRoute implements InboxRoute {

  private static final Logger LOG = Logger
      .getLogger(StartRequestedRoute.class);
  private static final String OCCURRENCE = "occurrenceId";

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
    MessageBody body = new MessageBody(message.body());
    Optional<StartedAt> start = body.object("start").map(StartedAt::of);
    if (start.isPresent() && start.get().lacksDefinition()) {
      return refused(message, start.get());
    }
    StartPoint point = start.map(StartedAt::point)
        .orElseGet(StartPoint::unchosen);
    Uni<String> recorded = recordRunStart
        .execute(new RecordRunStart.Command(requestOf(message, point),
            message.context()))
        .map(run -> "lifecycle=" + run.lifecycle().value()
            + start.map(at -> at.described(body)).orElse(""));
    return DeletedWorkspaceMessages.confirmed(recorded, message);
  }

  /**
   * Recusa o início por evento que não diz de qual definição ele é.
   *
   * <p>
   * WHY: a mensagem é a mesma em cada entrega, e pedir de novo só a levaria à
   * DLQ; a linha diz o cartão que ficou sem execução.
   */
  private static Uni<String> refused(InboxMessage message, StartedAt start) {
    MessageBody body = new MessageBody(message.body());
    String run = body.text("runId");
    String card = body.text("cardId");
    String occurrence = body.optionalText(OCCURRENCE).orElse("");
    LogContext.during(message.logFields(),
        () -> LOG.warnf("Início por evento recusado: falta a definição do"
            + " evento run=%s cartão=%s nó=%s gatilho=%s occurrenceId=%s"
            + " eventId=%s", run, card, start.node(), start.kind(),
            occurrence, message.eventId()));
    return Uni.createFrom().item("refused=no-definition");
  }

  private static StartRequest requestOf(InboxMessage message,
      StartPoint start) {
    MessageBody body = new MessageBody(message.body());
    return new StartRequest(new WorkspaceId(message.workspaceId()),
        new RunId(body.text("runId")), new CardId(body.text("cardId")),
        new BoardId(body.text("boardId")),
        new BindingRef(body.text("bindingKey"), body.integer("bindingVersion")),
        new ProcessRef(body.text("processId"), body.integer("processVersion")),
        body.texts("milestones"), triggerOf(body.text("trigger")),
        body.optionalText("cardAssignee").map(PersonId::new),
        message.context().chain(), start);
  }

  private static Trigger triggerOf(String value) {
    for (Trigger trigger : Trigger.values()) {
      if (trigger.value().equals(value)) {
        return trigger;
      }
    }
    throw new MalformedMessage("Gatilho desconhecido: " + value);
  }

  /** O Início do pedido: o nó, o que o disparou e a definição do evento. */
  private record StartedAt(String node, String kind,
      Optional<String> definition, Map<String, Object> values) {

    private static final String PLAIN = "none";
    private static final Set<String> KINDS = Set.of(PLAIN,
        EventDefinition.Type.TIMER.value(),
        EventDefinition.Type.SIGNAL.value(),
        EventDefinition.Type.MESSAGE.value());

    static StartedAt of(MessageBody start) {
      String kind = start.text("kind");
      if (!KINDS.contains(kind)) {
        throw new MalformedMessage("Tipo de Início desconhecido: " + kind);
      }
      return new StartedAt(start.text("nodeId"), kind,
          start.optionalText("definitionId"), start.payload("values"));
    }

    boolean lacksDefinition() {
      return !PLAIN.equals(kind) && definition.isEmpty();
    }

    StartPoint point() {
      return PLAIN.equals(kind)
          ? new StartPoint.Plain(node)
          : new StartPoint.Triggered(node, definition.orElseThrow(), values);
    }

    String described(MessageBody body) {
      return " início=" + node + " gatilho=" + kind
          + body.optionalText(OCCURRENCE)
              .map(occurrence -> " occurrenceId=" + occurrence).orElse("");
    }
  }
}
