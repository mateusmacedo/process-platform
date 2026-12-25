package dev.processplatform.board.consumer.adapters.in.stream;

import java.util.Optional;
import java.util.Set;

import dev.processplatform.outbox.MessageSpan;
import dev.processplatform.outbox.Messages;

/**
 * O span de uma execução das funções que a agenda aciona, com o nome da função
 * ({@code process reconciler}), numa lista fechada (ADR 0055). A execução é a
 * raiz do próprio trace, sem link, porque o evento da agenda não vem de um
 * fato; o que ela grava leva o contexto dela.
 */
final class FunctionSpans {

  static final String RECONCILER = "reconciler";
  static final String SCHEDULE_SWEEP = "schedule-sweep";
  private static final Messages FUNCTIONS = Messages
      .withSchemasAndCommands(Set.of(RECONCILER, SCHEDULE_SWEEP));

  private FunctionSpans() {
  }

  static MessageSpan open(String function) {
    return MessageSpan.process(function, Optional.empty(), FUNCTIONS);
  }
}
