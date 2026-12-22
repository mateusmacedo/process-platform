package dev.processplatform.board.consumer.adapters.in.stream;

import static org.junit.jupiter.api.Assertions.assertNotNull;

import org.junit.jupiter.api.Test;

import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import jakarta.inject.Named;

/**
 * A aplicação sobe com o reconciliador e as dependências dele montados pelo
 * CDI; a execução de verdade, que lê a tabela, fica no teste do handler.
 */
@QuarkusTest
class ReconcilerHandlerWiringTest {

  @Inject
  @Named("reconciler")
  ReconcilerHandler handler;

  @Test
  void findsTheHandlerByTheNameOfTheFunction() {
    assertNotNull(handler);
  }
}
