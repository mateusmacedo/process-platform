package dev.processplatform.run.consumer.config;

import java.time.Clock;

import dev.processplatform.outbox.Messages;
import dev.processplatform.outbox.OutboxSettings;
import dev.processplatform.run.core.domain.model.InternalCommands;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Singleton;

/**
 * A raiz de composição do consumidor: o que a lib {@code outbox} pede para
 * montar o publicador e a varredura na tabela do {@code run}.
 */
@ApplicationScoped
public class UseCases {

  /** NOTE: {@code Singleton}, porque um record não aceita proxy. */
  @Produces
  @Singleton
  OutboxSettings outboxSettings(ConsumerConfig config) {
    return new OutboxSettings(config.tableName(), config.domainBusArn(),
        Messages.withSchemasAndCommands(InternalCommands.TYPES));
  }

  /** NOTE: {@code Singleton}, porque um {@code Clock} do JDK não aceita proxy. */
  @Produces
  @Singleton
  Clock clock() {
    return Clock.systemUTC();
  }
}
