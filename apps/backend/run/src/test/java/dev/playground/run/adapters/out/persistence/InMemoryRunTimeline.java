package dev.playground.run.adapters.out.persistence;

import io.quarkus.test.Mock;
import jakarta.inject.Singleton;

/** O fake da linha do tempo como bean dos testes do Quarkus. */
@Mock
@Singleton
public class InMemoryRunTimeline
    extends
      dev.playground.run.core.application.service.InMemoryRunTimeline {
}
