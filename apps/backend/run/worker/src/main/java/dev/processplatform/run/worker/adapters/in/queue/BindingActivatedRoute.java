package dev.processplatform.run.worker.adapters.in.queue;

import java.time.Instant;
import java.util.Map;

import org.jboss.logging.Logger;

import dev.processplatform.outbox.LogContext;
import dev.processplatform.process.graph.domain.model.EventDefinition;
import dev.processplatform.run.core.application.service.ActivateStartSubscriptions;
import dev.processplatform.run.core.application.service.ActivateStartSubscriptions.Activation;
import dev.processplatform.run.core.application.service.ActivateStartSubscriptions.Effect;
import dev.processplatform.run.core.domain.model.BindingRef;
import dev.processplatform.run.core.domain.model.BoardId;
import dev.processplatform.run.core.domain.model.ProcessRef;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;

/**
 * O vínculo que o {@code board} ativou ({@code binding.activated.v1}): inscreve
 * os Inícios por evento da versão dele, com o {@code ActivateStartSubscriptions}.
 * O tempo conta do instante do fato, e não do da entrega.
 *
 * <p>
 * NOTE: uma linha com as contagens, zero incluído, e mais uma por Início que não
 * dispara ou cuja data já tinha passado.
 */
@ApplicationScoped
public class BindingActivatedRoute implements InboxRoute {

  private static final Logger LOG = Logger
      .getLogger(BindingActivatedRoute.class);
  private static final String BY_EVENT = "event";
  private static final Map<String, Boolean> TRIGGERS = Map.of(BY_EVENT, true,
      "column", false);

  private final ActivateStartSubscriptions activate;

  public BindingActivatedRoute(ActivateStartSubscriptions activate) {
    this.activate = activate;
  }

  @Override
  public String type() {
    return "binding.activated.v1";
  }

  @Override
  public Uni<String> deliver(InboxMessage message) {
    ActivateStartSubscriptions.Command command = commandOf(message);
    Uni<String> activated = activate.execute(command)
        .invoke(activation -> LogContext.during(message.logFields(),
            () -> register(message, command, activation)))
        .replaceWith(OWN_LINE);
    return DeletedWorkspaceMessages.confirmed(activated, message);
  }

  private static ActivateStartSubscriptions.Command commandOf(
      InboxMessage message) {
    MessageBody body = new MessageBody(message.body());
    String trigger = body.text("trigger");
    if (!TRIGGERS.containsKey(trigger)) {
      throw new MalformedMessage("Gatilho desconhecido: " + trigger);
    }
    Instant activatedAt = message.occurredAt().orElseThrow(
        () -> new MalformedMessage("Falta o instante da ativação"));
    return new ActivateStartSubscriptions.Command(
        new WorkspaceId(message.workspaceId()),
        new BoardId(body.text("boardId")),
        new BindingRef(body.text("bindingKey"), body.integer("bindingVersion")),
        new ProcessRef(body.text("processId"), body.integer("processVersion")),
        TRIGGERS.get(trigger), activatedAt, message.context().correlationId());
  }

  private static void register(InboxMessage message,
      ActivateStartSubscriptions.Command command, Activation activation) {
    BindingRef binding = command.binding();
    ProcessRef process = command.process();
    LOG.logf(levelOf(activation), "Vínculo ativado: vínculo=%s versão=%d"
        + " processo=%s versãoDoProcesso=%d efeito=%s tempo=%d sinal=%d"
        + " mensagem=%d agendamentosEncerrados=%d eventId=%s", binding.key(),
        binding.version(), process.processId(), process.version(),
        activation.effect().value(),
        activation.countOf(EventDefinition.Type.TIMER),
        activation.countOf(EventDefinition.Type.SIGNAL),
        activation.countOf(EventDefinition.Type.MESSAGE),
        activation.closedTimers(), message.eventId());
    activation.withProblem().forEach(start -> LOG.warnf(
        "Início que não dispara; o vínculo mostra o motivo: vínculo=%s"
            + " versão=%d processo=%s versãoDoProcesso=%d nó=%s gatilho=%s"
            + " eventId=%s",
        binding.key(), binding.version(), process.processId(),
        process.version(), start.node(), start.trigger().value(),
        message.eventId()));
    activation.pastAt(command.activatedAt()).forEach(start -> LOG.infof(
        "Data do Início já passada na ativação; ele dispara uma vez:"
            + " vínculo=%s versão=%d nó=%s eventId=%s",
        binding.key(), binding.version(), start.node(), message.eventId()));
  }

  /** NOTE: o vínculo que aponta uma versão inexistente nunca dispara. */
  private static Logger.Level levelOf(Activation activation) {
    return activation.effect() == Effect.VERSION_NOT_FOUND
        ? Logger.Level.WARN
        : Logger.Level.INFO;
  }
}
