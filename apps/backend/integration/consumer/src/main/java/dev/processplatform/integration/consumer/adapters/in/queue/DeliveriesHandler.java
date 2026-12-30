package dev.processplatform.integration.consumer.adapters.in.queue;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.jboss.logging.Logger;

import com.amazonaws.services.lambda.runtime.Context;
import com.amazonaws.services.lambda.runtime.RequestStreamHandler;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.integration.consumer.adapters.out.queue.DeliveryMessages;
import dev.processplatform.integration.core.application.service.AttemptDelivery;
import dev.processplatform.integration.core.domain.model.DeliveryAttempt;
import dev.processplatform.outbox.MessageSpan;
import dev.processplatform.outbox.MetricLines;
import jakarta.inject.Inject;
import jakarta.inject.Named;

/**
 * A função {@code deliveries}: o lote da {@code integration-deliveries}. Cada
 * mensagem é uma tentativa, e o resultado do envio fica gravado na entrega; só
 * uma falha de infraestrutura (a gravação, o cofre, a fila) volta em
 * {@code batchItemFailures} para a fila entregar de novo.
 *
 * <p>
 * WHY: o lote é de duas mensagens, porque cada tentativa pode gastar até o
 * tempo
 * de conexão, de resposta e de DNS, e o pior lote precisa caber no tempo da
 * função. A mensagem repetida não envia de novo: a tentativa confere a posição
 * esperada antes de agir.
 */
@Named("deliveries")
public class DeliveriesHandler implements RequestStreamHandler {

  static final Duration ATTEMPT_TIMEOUT = Duration.ofSeconds(25);

  private static final Logger LOG = Logger.getLogger(DeliveriesHandler.class);
  private static final String EFFECT = "webhook";

  private final ObjectMapper json;
  private final AttemptDelivery attempt;
  private final MetricLines metrics;

  @Inject
  public DeliveriesHandler(ObjectMapper json, AttemptDelivery attempt) {
    this(json, attempt, MetricLines.ofThisApplication());
  }

  DeliveriesHandler(ObjectMapper json, AttemptDelivery attempt,
      MetricLines metrics) {
    this.metrics = Objects.requireNonNull(metrics, "metrics");
    this.json = Objects.requireNonNull(json, "json");
    this.attempt = Objects.requireNonNull(attempt, "attempt");
  }

  @Override
  public void handleRequest(InputStream input, OutputStream output,
      Context context) throws IOException {
    JsonNode batch = json.readTree(input);
    List<String> failed = new ArrayList<>();
    for (JsonNode sqsRecord : batch.path("Records")) {
      String messageId = sqsRecord.path("messageId").asText("");
      if (!handled(messageId, sqsRecord.path("body").asText(""))) {
        failed.add(messageId);
      }
    }
    LOG.infof("Deliveries batch handled messages=%d failed=%d",
        batch.path("Records").size(), failed.size());
    json.writeValue(output, BatchResponse.of(json, failed));
  }

  private boolean handled(String messageId, String body) {
    try (MessageSpan span = MessageSpan
        .processWebhookDelivery(DeliveryMessages.traceparentOf(body))) {
      return attempted(messageId, body, span);
    }
  }

  private boolean attempted(String messageId, String body, MessageSpan span) {
    try {
      DeliveryAttempt message = DeliveryMessages.decode(body);
      AttemptDelivery.Outcome outcome = attempt.execute(message)
          .await().atMost(ATTEMPT_TIMEOUT);
      LOG.infof("Delivery attempt finished messageId=%s deliveryId=%s"
          + " outcome=%s", messageId, message.delivery().value(), outcome);
      if (outcome == AttemptDelivery.Outcome.WORKSPACE_DELETED) {
        refused(message);
      }
      return true;
    } catch (IOException | RuntimeException failure) {
      span.failed(failure);
      LOG.warnf(failure, "Delivery attempt failed; SQS delivers it again"
          + " messageId=%s", messageId);
      return false;
    }
  }

  private void refused(DeliveryAttempt message) {
    LOG.infof("Effect refused: workspace deleted effect=%s workspaceId=%s",
        EFFECT, message.workspace().value());
    metrics.count(MetricLines.DELETED_WORKSPACE_REFUSALS, 1,
        Map.of("effect", EFFECT));
  }
}
