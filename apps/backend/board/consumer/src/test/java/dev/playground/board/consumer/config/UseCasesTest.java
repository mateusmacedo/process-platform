package dev.playground.board.consumer.config;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import dev.playground.board.consumer.config.ConsumerConfig;
import dev.playground.board.core.application.service.AutomationBoardPorts;
import dev.playground.board.core.application.service.AutomationRulePorts;
import dev.playground.board.core.domain.port.out.Automations;
import dev.playground.board.core.domain.port.out.Bindings;
import dev.playground.board.core.domain.port.out.CardFieldsValidator;
import dev.playground.board.core.domain.port.out.CardTypes;
import dev.playground.board.core.domain.port.out.Boards;
import dev.playground.board.core.domain.port.out.Columns;
import dev.playground.process.graph.domain.port.out.ExpressionEngine;
import jakarta.enterprise.inject.Produces;
import java.lang.reflect.Method;
import java.time.Clock;
import java.time.Duration;
import java.util.Arrays;
import org.junit.jupiter.api.Test;

/**
 * Cada produtor da raiz de composição do consumer monta o seu caso de uso com
 * as dependências recebidas, sem ler o ambiente nem fazer I/O.
 */
class UseCasesTest {

  @Test
  void everyProducerBuildsItsUseCaseFromItsDependencies() throws Exception {
    UseCases useCases = new UseCases();
    int producers = 0;
    for (Method method : UseCases.class.getDeclaredMethods()) {
      if (!method.isAnnotationPresent(Produces.class)) {
        continue;
      }
      producers++;
      method.setAccessible(true);
      Object[] arguments = Arrays.stream(method.getParameterTypes())
          .map(UseCasesTest::standIn).toArray();
      assertNotNull(method.invoke(useCases, arguments), method.getName());
    }
    assertTrue(producers > 0);
  }

  /** A configuração do consumer, com os nomes que os produtores leem. */
  private static Object standIn(Class<?> type) {
    if (type == Clock.class) {
      return Clock.systemUTC();
    }
    if (type == ConsumerConfig.class) {
      ConsumerConfig config = mock(ConsumerConfig.class);
      when(config.tableName()).thenReturn("board-test");
      when(config.domainBusArn())
          .thenReturn("arn:aws:events:us-east-1:0:bus/test");
      when(config.capacityWaitTimeout()).thenReturn(Duration.ofHours(24));
      return config;
    }
    if (type == AutomationBoardPorts.class) {
      return new AutomationBoardPorts(mock(Boards.class), mock(Columns.class),
          mock(CardTypes.class), mock(Bindings.class));
    }
    if (type == AutomationRulePorts.class) {
      return new AutomationRulePorts(mock(Automations.class),
          mock(ExpressionEngine.class), mock(CardFieldsValidator.class));
    }
    return mock(type);
  }
}
