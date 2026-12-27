package dev.processplatform.run.worker.adapters.in.queue;

import org.jboss.logging.Logger;

import dev.processplatform.outbox.LogContext;
import dev.processplatform.run.core.application.service.RemoveStartSubscriptions;
import dev.processplatform.run.core.domain.model.BindingRef;
import dev.processplatform.run.core.domain.model.BoardId;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;

/**
 * O vínculo que o {@code board} removeu ({@code binding.removed.v1}): tira os
 * Inícios que ele inscreveu e encerra os agendamentos deles, com o
 * {@code RemoveStartSubscriptions}.
 */
@ApplicationScoped
public class BindingRemovedRoute implements InboxRoute {

  private static final Logger LOG = Logger.getLogger(BindingRemovedRoute.class);

  private final RemoveStartSubscriptions remove;

  public BindingRemovedRoute(RemoveStartSubscriptions remove) {
    this.remove = remove;
  }

  @Override
  public String type() {
    return "binding.removed.v1";
  }

  @Override
  public Uni<String> deliver(InboxMessage message) {
    MessageBody body = new MessageBody(message.body());
    BindingRef binding = new BindingRef(body.text("bindingKey"),
        body.integer("bindingVersion"));
    return remove
        .ofBinding(new WorkspaceId(message.workspaceId()),
            new BoardId(body.text("boardId")), binding)
        .invoke(removal -> LogContext.during(message.logFields(),
            () -> LOG.infof("Vínculo removido: vínculo=%s versão=%d inícios=%d"
                + " agendamentosEncerrados=%d desatualizada=%s eventId=%s",
                binding.key(), binding.version(), removal.starts(),
                removal.closedTimers(), removal.outdated(),
                message.eventId())))
        .replaceWith(OWN_LINE);
  }
}
