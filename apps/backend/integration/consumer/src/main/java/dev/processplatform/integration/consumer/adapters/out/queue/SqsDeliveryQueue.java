package dev.processplatform.integration.consumer.adapters.out.queue;

import java.util.Objects;

import org.eclipse.microprofile.config.inject.ConfigProperty;

import dev.processplatform.integration.core.domain.model.DeliveryAttempt;
import dev.processplatform.integration.core.domain.port.out.DeliveryQueue;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import software.amazon.awssdk.services.sqs.SqsAsyncClient;

/**
 * Publica uma tentativa na {@code integration-deliveries}, pelo cliente do SQS.
 */
@ApplicationScoped
public class SqsDeliveryQueue implements DeliveryQueue {

  private final SqsAsyncClient sqs;
  private final String queueUrl;

  @Inject
  public SqsDeliveryQueue(SqsAsyncClient sqs,
      @ConfigProperty(
          name = "integration.deliveries-queue-url") String queueUrl) {
    this.sqs = Objects.requireNonNull(sqs, "sqs");
    this.queueUrl = Objects.requireNonNull(queueUrl, "queueUrl");
  }

  @Override
  public Uni<Void> publish(DeliveryAttempt attempt) {
    String body = DeliveryMessages.encode(attempt);
    return Uni.createFrom()
        .completionStage(() -> sqs.sendMessage(request -> request
            .queueUrl(queueUrl).messageBody(body)))
        .replaceWithVoid();
  }
}
