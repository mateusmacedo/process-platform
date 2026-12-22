package dev.processplatform.outbox;

import io.smallrye.mutiny.Uni;

/**
 * O que a aplicação faz com cada registro do stream: traduz o registro e
 * chama o caso de uso do núcleo. A falha marca o registro para a Lambda
 * entregar de novo, então quem implementa precisa ser idempotente.
 */
public interface StreamChanges {

  Uni<Void> apply(StreamRecord change);
}
