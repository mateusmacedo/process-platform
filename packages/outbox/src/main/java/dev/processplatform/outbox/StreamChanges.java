package dev.processplatform.outbox;

import java.util.Optional;

import io.smallrye.mutiny.Uni;

/**
 * O que a aplicação faz com cada registro do stream: traduz o registro e
 * chama o caso de uso do núcleo. A falha marca o registro para a Lambda
 * entregar de novo, então quem implementa precisa ser idempotente.
 */
public interface StreamChanges {

  Uni<Void> apply(StreamRecord change);

  /**
   * O tipo do fato que o consumidor trata neste registro, para o trace dele
   * (ADR 0055); vazio, o registro não abre span. Não pode lançar.
   */
  default Optional<String> tracedType(StreamRecord change) {
    return Optional.empty();
  }
}
