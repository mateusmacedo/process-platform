package dev.playground.process.adapters.out.persistence;

import io.quarkus.test.Mock;
import jakarta.inject.Singleton;

/**
 * O fake das definições como bean dos testes do Quarkus.
 *
 * <p>
 * WHY: {@code Singleton}, e não {@code ApplicationScoped}, porque o fake do
 * núcleo só tem construtor com parâmetros, e o Quarkus não gera o construtor
 * sem argumentos que o proxy de um bean de escopo normal exige.
 */
@Mock
@Singleton
public class InMemoryDefinitions
    extends
      dev.playground.process.core.application.service.InMemoryDefinitions {

  InMemoryDefinitions(InMemoryReceipts receipts) {
    super(receipts);
  }
}
