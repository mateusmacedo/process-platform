package dev.playground.run.adapters.out.persistence;

import io.quarkus.test.Mock;
import jakarta.enterprise.context.ApplicationScoped;

/** O fake da linha do tempo como bean dos testes do Quarkus. */
@Mock
@ApplicationScoped
public class InMemoryRunTimeline
    extends
      dev.playground.run.core.application.service.InMemoryRunTimeline {
}
