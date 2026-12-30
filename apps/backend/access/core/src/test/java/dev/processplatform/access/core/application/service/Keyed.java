package dev.processplatform.access.core.application.service;

import java.util.concurrent.atomic.AtomicInteger;

import dev.processplatform.idempotency.IdempotencyKey;
import io.smallrye.mutiny.Uni;

/**
 * NOTE: para o teste da regra do comando: cada chamada leva uma chave nova, como
 * um pedido que ninguém repetiu, e devolve só a resposta.
 */
final class Keyed {

  private static final AtomicInteger KEYS = new AtomicInteger();

  private Keyed() {
  }

  static CommandKey fresh() {
    int number = KEYS.incrementAndGet();
    return new CommandKey(new IdempotencyKey("fresh-" + number),
        "hash-" + number);
  }

  static <T> Uni<T> once(Uni<Replayable<T>> request) {
    return request.map(Replayable::value);
  }
}
