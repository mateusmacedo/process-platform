package dev.processplatform.process.adapters.out.persistence;

import io.quarkus.test.Mock;
import jakarta.inject.Singleton;

/**
 * O fake do núcleo como bean dos testes do Quarkus, no lugar do adaptador; a
 * gravação de verdade é testada no adaptador.
 *
 * <p>
 * NOTE: {@code Singleton}, porque o fake do núcleo não tem escopo normal.
 */
@Mock
@Singleton
public class InMemoryReceipts
    extends
      dev.processplatform.process.core.application.service.InMemoryReceipts {
}
