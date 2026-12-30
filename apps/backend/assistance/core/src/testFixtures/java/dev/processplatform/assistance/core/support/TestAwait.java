package dev.processplatform.assistance.core.support;

import java.time.Duration;

import io.smallrye.mutiny.Uni;

/** Espera o resultado de um {@link Uni} no teste, com prazo. */
public final class TestAwait {

  private static final Duration LIMIT = Duration.ofSeconds(10);

  private TestAwait() {
  }

  public static <T> T awaitResult(Uni<T> uni) {
    return uni.await().atMost(LIMIT);
  }
}
