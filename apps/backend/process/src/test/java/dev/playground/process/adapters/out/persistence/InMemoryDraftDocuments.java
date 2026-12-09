package dev.playground.process.adapters.out.persistence;

import io.quarkus.test.Mock;
import jakarta.inject.Singleton;

/** O fake dos documentos de rascunho como bean dos testes do Quarkus. */
@Mock
@Singleton
public class InMemoryDraftDocuments
    extends
      dev.playground.process.core.application.service.InMemoryDraftDocuments {
}
