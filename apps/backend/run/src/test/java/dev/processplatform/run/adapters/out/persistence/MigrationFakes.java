package dev.processplatform.run.adapters.out.persistence;

import dev.processplatform.run.core.application.service.InMemoryMigrationAnalyses;
import dev.processplatform.run.core.application.service.InMemoryMigrationBatches;
import dev.processplatform.run.core.application.service.InMemoryMigrationPlans;
import dev.processplatform.run.core.application.service.InMemoryMigrationReceipts;
import dev.processplatform.run.core.application.service.InMemoryMigrationRecords;
import dev.processplatform.run.core.application.service.InMemoryMigrationRequests;
import dev.processplatform.run.core.application.service.InMemoryProcessGraphs;
import io.quarkus.test.Mock;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;

/**
 * Os fakes das portas de migração nos testes das rotas: as gravações e leituras
 * ficam em memória, e o grafo vem de um mapa, sem chamar o DynamoDB nem o
 * {@code process}. Cada fake é um bean único, para as rotas e o teste verem o
 * mesmo estado.
 */
public final class MigrationFakes {

  private MigrationFakes() {
  }

  /**
   * NOTE: {@code Singleton}, como os fakes que o recebem no construtor: sem
   * proxy, todos leem e gravam no mesmo objeto.
   */
  @Mock
  @Singleton
  public static class Receipts extends InMemoryMigrationReceipts {
  }

  /** NOTE: {@code Singleton}, para os fakes dividirem os mesmos recibos. */
  @Mock
  @Singleton
  public static class Plans extends InMemoryMigrationPlans {

    @Inject
    public Plans(Receipts receipts) {
      super(receipts);
    }
  }

  @Mock
  @ApplicationScoped
  public static class Analyses extends InMemoryMigrationAnalyses {
  }

  /**
   * NOTE: {@code Singleton}, porque o fake do núcleo não tem construtor sem
   * argumentos e por isso não aceita o proxy de um bean de escopo normal.
   */
  @Mock
  @Singleton
  public static class Batches extends InMemoryMigrationBatches {

    @Inject
    public Batches(Receipts receipts) {
      super(receipts);
    }
  }

  @Mock
  @ApplicationScoped
  public static class Records extends InMemoryMigrationRecords {
  }

  @Mock
  @ApplicationScoped
  public static class Graphs extends InMemoryProcessGraphs {
  }

  /**
   * NOTE: {@code Singleton}, porque o fake do núcleo não tem construtor sem
   * argumentos e por isso não aceita o proxy de um bean de escopo normal.
   */
  @Mock
  @Singleton
  public static class Requests extends InMemoryMigrationRequests {

    @Inject
    public Requests(Analyses analyses, Batches batches, Records records) {
      super(analyses, batches, records);
    }
  }
}
