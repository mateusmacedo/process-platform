package dev.processplatform.run.worker.adapters.in.engine;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.jboss.logging.Logger;

import dev.processplatform.outbox.LogContext;
import dev.processplatform.outbox.MetricLines;
import dev.processplatform.run.core.application.service.DeliverRetainedMessages;
import dev.processplatform.run.core.application.service.DeliverRetainedMessages.Delivered;
import dev.processplatform.run.core.application.service.DeliverRetainedMessages.Wait;
import dev.processplatform.run.core.domain.model.ActivationId;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.worker.adapters.in.engine.RetainedLookup.RetainedWait;
import io.smallrye.mutiny.Uni;
import jakarta.inject.Inject;
import jakarta.enterprise.context.ApplicationScoped;

/**
 * Entrega às esperas que abriram a mensagem guardada antes delas e registra
 * cada entrega: a linha, com as chaves da execução, e a medida de quanto tempo
 * a mensagem ficou guardada ({@code MessageRetentionTime}, EMF), que diz se o
 * prazo declarado está bem escolhido.
 *
 * <p>
 * NOTE: a linha e a medida levam o nome e os ids; os valores da carga e os das
 * chaves de correlação nunca.
 */
@ApplicationScoped
public class RetainedDeliveries {

  private static final Logger LOG = Logger.getLogger(RetainedDeliveries.class);

  private final DeliverRetainedMessages deliverRetained;
  private final MetricLines metrics;

  @Inject
  public RetainedDeliveries(DeliverRetainedMessages deliverRetained) {
    this(deliverRetained, MetricLines.ofThisApplication());
  }

  RetainedDeliveries(DeliverRetainedMessages deliverRetained,
      MetricLines metrics) {
    this.deliverRetained = deliverRetained;
    this.metrics = metrics;
  }

  Uni<List<Delivered>> deliver(RetainedLookup lookup) {
    List<Wait> waits = lookup.waits().stream()
        .map(RetainedDeliveries::waitOf).toList();
    return deliverRetained
        .execute(new DeliverRetainedMessages.Command(
            new WorkspaceId(lookup.workspaceId()), new RunId(lookup.runId()),
            waits))
        .invoke(delivered -> delivered
            .forEach(received -> register(lookup, received)));
  }

  private static Wait waitOf(RetainedWait wait) {
    return new Wait(new ActivationId(wait.activation()), wait.messageName(),
        wait.keys(), wait.retention(), wait.keepsWaiting());
  }

  private void register(RetainedLookup lookup, Delivered received) {
    String messageName = received.message().messageName();
    String activation = received.activation().value();
    Map<String, String> fields = new HashMap<>();
    fields.put(LogContext.WORKSPACE_ID, lookup.workspaceId());
    fields.put(LogContext.RUN_ID, lookup.runId());
    fields.put(LogContext.ACTIVATION_ID, activation);
    fields.put(LogContext.OPERATION_ID, lookup.correlationId());
    LogContext.during(fields,
        () -> LOG.infof("Mensagem guardada entregue à espera que abriu: run=%s"
            + " ativação=%s mensagem=%s messageId=%s guardada=%s operação=%s",
            lookup.runId(), activation, messageName,
            received.message().messageId(), received.heldFor(),
            lookup.correlationId()));
    metrics.milliseconds(MetricLines.MESSAGE_RETENTION_TIME,
        received.heldFor(), Map.of("messageName", messageName, "workspaceId",
            lookup.workspaceId()));
  }
}
