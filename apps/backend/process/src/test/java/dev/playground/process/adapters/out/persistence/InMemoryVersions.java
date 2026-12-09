package dev.playground.process.adapters.out.persistence;

import io.quarkus.test.Mock;
import jakarta.inject.Singleton;

/** O fake das versões como bean dos testes do Quarkus. */
@Mock
@Singleton
public class InMemoryVersions
    extends
      dev.playground.process.core.application.service.InMemoryVersions {

  InMemoryVersions(InMemoryDefinitions definitions,
      InMemoryDraftDocuments documents, InMemoryReceipts receipts) {
    super(definitions, documents, receipts);
  }
}
