package dev.processplatform.integration.consumer.adapters.in.stream;

import java.util.Optional;
import java.util.Set;

import dev.processplatform.outbox.MessageSpan;
import dev.processplatform.outbox.Messages;

/**
 * O span de uma execução das funções que não tratam uma mensagem, com o nome da
 * função no lugar do tipo ({@code process stream}) e sem link, porque nenhum
 * fato a causa (ADR 0055).
 */
final class FunctionSpans {

  static final String STREAM = "stream";
  static final String DELIVERY_SWEEP = "delivery-sweep";
  private static final Messages FUNCTIONS = Messages
      .withSchemasAndCommands(Set.of(STREAM, DELIVERY_SWEEP));

  private FunctionSpans() {
  }

  static MessageSpan of(String function) {
    return MessageSpan.process(function, Optional.empty(), FUNCTIONS);
  }
}
