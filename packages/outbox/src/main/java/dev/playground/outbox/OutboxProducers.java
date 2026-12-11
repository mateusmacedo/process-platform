package dev.playground.outbox;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Singleton;
import java.time.Clock;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.eventbridge.EventBridgeAsyncClient;

/**
 * Monta o publicador e a varredura para os handlers, sobre os clientes que as
 * extensões da aplicação produzem e o {@link OutboxSettings} e o
 * {@link Clock} que a raiz de composição dela produz.
 *
 * <p>
 * NOTE: {@code Singleton}, porque as classes não têm construtor sem
 * argumentos para o proxy de um escopo normal.
 */
@ApplicationScoped
public class OutboxProducers {

  @Produces
  @Singleton
  OutboxPublisher publisher(DynamoDbAsyncClient dynamo,
      EventBridgeAsyncClient events, OutboxSettings settings, Clock clock) {
    return new OutboxPublisher(dynamo, events, settings, clock);
  }

  @Produces
  @Singleton
  OutboxSweep sweep(DynamoDbAsyncClient dynamo, OutboxPublisher publisher,
      OutboxSettings settings, Clock clock) {
    return new OutboxSweep(dynamo, publisher, settings, clock);
  }
}
