package dev.playground.board.core.domain.model;

/**
 * Fatos do cartão (ADR 0037), dos quais sai o histórico dele.
 *
 * <p>
 * NOTE: a mudança de descrição não leva o texto, como o histórico do painel,
 * que só registra que ela mudou.
 */
public sealed interface CardFact extends DomainFact {

  record CardCreated(Occurrence occurrence, String boardId, String columnId,
      long number, String title) implements CardFact {

    @Override
    public String type() {
      return "card.created.v1";
    }
  }

  record CardRetitled(Occurrence occurrence, String title)
      implements
        CardFact {

    @Override
    public String type() {
      return "card.retitled.v1";
    }
  }

  record CardDescriptionChanged(Occurrence occurrence) implements CardFact {

    @Override
    public String type() {
      return "card.description-changed.v1";
    }
  }

  /** NOTE: na mesma coluna, {@code fromColumnId} e {@code toColumnId} são iguais. */
  record CardMoved(Occurrence occurrence, String fromColumnId,
      String toColumnId, String position) implements CardFact {

    @Override
    public String type() {
      return "card.moved.v1";
    }
  }

  /**
   * O cartão entrou numa coluna de limite flexível já cheia; {@code occupancy}
   * conta o cartão que entrou.
   */
  record WipLimitExceeded(Occurrence occurrence, String columnId,
      int occupancy, int limit) implements CardFact {

    @Override
    public String type() {
      return "card.wip-limit-exceeded.v1";
    }
  }
}
