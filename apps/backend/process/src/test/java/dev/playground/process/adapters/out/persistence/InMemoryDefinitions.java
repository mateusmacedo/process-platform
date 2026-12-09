package dev.playground.process.adapters.out.persistence;

import io.quarkus.test.Mock;
import jakarta.inject.Singleton;

/** O fake das definições como bean dos testes do Quarkus. */
@Mock
@Singleton
public class InMemoryDefinitions
    extends
      dev.playground.process.core.application.service.InMemoryDefinitions {

  InMemoryDefinitions(InMemoryReceipts receipts) {
    super(receipts);
  }
}
