package dev.playground.board.core.domain.model;

import java.util.List;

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

  /** O cartão passou a ser do tipo {@code typeId}, com os valores dele. */
  record CardTypeChanged(Occurrence occurrence, String typeId)
      implements
        CardFact {

    @Override
    public String type() {
      return "card.type-changed.v1";
    }
  }

  /** O cartão voltou ao tipo padrão, sem tipo do catálogo e sem valores. */
  record CardTypeCleared(Occurrence occurrence) implements CardFact {

    @Override
    public String type() {
      return "card.type-cleared.v1";
    }
  }

  /**
   * Os campos que ganharam, perderam ou trocaram de valor; como a descrição,
   * o fato não leva os valores.
   */
  record CardFieldsChanged(Occurrence occurrence, List<String> fields)
      implements
        CardFact {

    public CardFieldsChanged {
      fields = List.copyOf(fields);
    }

    @Override
    public String type() {
      return "card.fields-changed.v1";
    }
  }
}
