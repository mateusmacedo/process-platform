package dev.processplatform.process.adapters.out.persistence;

import io.quarkus.test.Mock;
import jakarta.enterprise.context.ApplicationScoped;

/** O fake dos documentos de rascunho como bean dos testes do Quarkus. */
@Mock
@ApplicationScoped
public class InMemoryDraftDocuments
    extends
      dev.processplatform.process.core.application.service.InMemoryDraftDocuments {
}
