package dev.processplatform.process.adapters.out.persistence;

import io.quarkus.test.Mock;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;

/**
 * O fake das conexões como bean dos testes do Quarkus, no lugar do adaptador;
 * a gravação de verdade é testada no adaptador.
 *
 * <p>
 * NOTE: {@code Singleton}, porque o fake do núcleo não tem escopo normal.
 */
@Mock
@Singleton
public class InMemoryConnections
    extends
      dev.processplatform.process.core.application.service.InMemoryConnections {

  @Inject
  void keepReceipts(InMemoryReceipts receipts) {
    recordIn(receipts);
  }
}
