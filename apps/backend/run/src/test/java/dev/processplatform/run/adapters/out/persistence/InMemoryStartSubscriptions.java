package dev.processplatform.run.adapters.out.persistence;

import io.quarkus.test.Mock;
import jakarta.enterprise.context.ApplicationScoped;

/** O fake dos vínculos por evento como bean dos testes do Quarkus. */
@Mock
@ApplicationScoped
public class InMemoryStartSubscriptions
    extends
      dev.processplatform.run.core.application.service.InMemoryStartSubscriptions {
}
