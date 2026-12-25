package dev.processplatform.process.adapters.out.persistence;

import io.quarkus.test.Mock;
import jakarta.inject.Singleton;

/**
 * O fake das versões como bean dos testes do Quarkus.
 *
 * <p>
 * WHY: {@code Singleton}, e não {@code ApplicationScoped}, porque o fake do
 * núcleo só tem construtor com parâmetros, e o Quarkus não gera o construtor
 * sem argumentos que o proxy de um bean de escopo normal exige.
 */
@Mock
@Singleton
public class InMemoryVersions
    extends
      dev.processplatform.process.core.application.service.InMemoryVersions {

  InMemoryVersions(InMemoryDefinitions definitions,
      InMemoryDraftDocuments documents, InMemoryReceipts receipts,
      InMemoryConnections connections, InMemoryPartners partners) {
    super(definitions, documents, receipts, connections, partners);
  }
}
