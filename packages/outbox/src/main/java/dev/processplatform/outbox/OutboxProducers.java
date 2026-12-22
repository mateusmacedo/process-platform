package dev.processplatform.outbox;

import java.time.Clock;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.eventbridge.EventBridgeAsyncClient;

/**
 * Monta o publicador e a varredura para os handlers, sobre os clientes que as
 * extensões da aplicação produzem e o {@link OutboxSettings} e o
 * {@link Clock} que a raiz de composição dela produz.
 */
@ApplicationScoped
public class OutboxProducers {

  @Produces
  @ApplicationScoped
  OutboxPublisher publisher(DynamoDbAsyncClient dynamo,
      EventBridgeAsyncClient events, OutboxSettings settings, Clock clock) {
    return new OutboxPublisher(dynamo, events, settings, clock);
  }

  @Produces
  @ApplicationScoped
  OutboxSweep sweep(DynamoDbAsyncClient dynamo, OutboxPublisher publisher,
      OutboxSettings settings, Clock clock) {
    return new OutboxSweep(dynamo, publisher, settings, clock);
  }
}
