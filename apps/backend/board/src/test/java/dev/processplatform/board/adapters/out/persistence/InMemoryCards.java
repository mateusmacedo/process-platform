package dev.processplatform.board.adapters.out.persistence;

import io.quarkus.test.Mock;
import jakarta.inject.Singleton;

/**
 * O fake do núcleo como bean dos testes do Quarkus, no lugar do adaptador; a
 * gravação de verdade é testada no adaptador.
 *
 * NOTE: {@code Singleton}, porque o fake do núcleo não tem construtor sem
 * argumentos e por isso não aceita o proxy de um bean de escopo normal.
 */
@Mock
@Singleton
public class InMemoryCards
    extends
      dev.processplatform.board.core.application.service.InMemoryCards {

  InMemoryCards(InMemoryBoards boards, InMemoryColumns columns,
      InMemoryCardTypes cardTypes, InMemoryReceipts receipts) {
    super(boards, columns, cardTypes, receipts);
  }
}
