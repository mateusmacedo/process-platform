package dev.processplatform.integration.core.support;

import io.smallrye.mutiny.Uni;

/**
 * Espera o resultado de um {@link Uni} no teste, uma vez, sem bloqueio fora do
 * teste.
 */
public final class TestAwait {

  private TestAwait() {
  }

  public static <T> T awaitResult(Uni<T> uni) {
    return uni.await().indefinitely();
  }
}
