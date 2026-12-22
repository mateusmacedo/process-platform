package dev.processplatform.process.adapters.out.persistence;

import io.quarkus.test.Mock;
import jakarta.inject.Singleton;

/**
 * O fake do cofre de segredos como bean dos testes do Quarkus, no lugar do
 * Secrets Manager; a chamada de verdade é testada no adaptador.
 *
 * <p>
 * NOTE: {@code Singleton}, porque o fake do núcleo não tem escopo normal.
 */
@Mock
@Singleton
public class InMemoryConnectionSecrets
    extends
      dev.processplatform.process.core.application.service.InMemoryConnectionSecrets {
}
