package dev.processplatform.run.worker.adapters.in.engine;

import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.jboss.logging.Logger;

import dev.processplatform.outbox.LogContext;
import dev.processplatform.outbox.MetricLines;
import dev.processplatform.run.core.application.service.ExpireRetainedMessages;
import dev.processplatform.run.core.domain.model.RetainedMessage;
import dev.processplatform.run.core.domain.model.RunId;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;

/**
 * A atividade que apaga as mensagens guardadas que venceram sem ninguém a
 * esperar e registra cada uma, com a linha e a medida ({@code MessageExpired},
 * EMF): é o único rastro de que ela se perdeu.
 *
 * <p>
 * NOTE: {@code Singleton}, e não um bean de escopo normal, para o Temporal ler
 * a interface de atividade na própria classe. A linha leva o nome e os ids, e
 * nunca os valores da carga.
 */
@Singleton
public class MessageExpiryCheck implements MessageExpiryActivities {

  private static final Logger LOG = Logger.getLogger(MessageExpiryCheck.class);
  private static final Duration CALL_TIMEOUT = Duration.ofSeconds(25);

  private final ExpireRetainedMessages expireRetained;
  private final MetricLines metrics;

  @Inject
  public MessageExpiryCheck(ExpireRetainedMessages expireRetained) {
    this(expireRetained, MetricLines.ofThisApplication());
  }

  MessageExpiryCheck(ExpireRetainedMessages expireRetained,
      MetricLines metrics) {
    this.expireRetained = expireRetained;
    this.metrics = metrics;
  }

  @Override
  public MessageExpiryRound expireRetained() {
    return ScheduledRound.traced(MessageExpiryWorkflow.SCHEDULE_ID,
        this::expired);
  }

  private MessageExpiryRound expired() {
    List<RetainedMessage> expired = expireRetained.execute()
        .invoke(this::register).collect().asList().await()
        .atMost(CALL_TIMEOUT);
    return new MessageExpiryRound(expired.size());
  }

  private void register(RetainedMessage message) {
    String workspace = message.workspace().value();
    String sender = message.source().map(RunId::value).orElse(null);
    Map<String, String> fields = new HashMap<>();
    fields.put(LogContext.WORKSPACE_ID, workspace);
    fields.put(LogContext.RUN_ID, sender);
    LogContext.during(fields,
        () -> LOG.warnf("Mensagem guardada venceu sem ninguém a esperar;"
            + " ela foi apagada: workspace=%s mensagem=%s messageId=%s"
            + " desde=%s venceu=%s remetente=%s eventId=%s", workspace,
            message.messageName(), message.messageId(), message.arrivedAt(),
            message.expiresAt(), sender, message.deliveryId()));
    metrics.count(MetricLines.MESSAGE_EXPIRED, 1, Map.of("messageName",
        message.messageName(), "workspaceId", workspace));
  }
}
