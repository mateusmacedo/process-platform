package dev.processplatform.board.core.domain.model;

import java.util.List;

/**
 * Fatos do tipo de cartão do catálogo de um quadro (ADR 0037).
 *
 * <p>
 * NOTE: os campos vão pelos nomes; o esquema inteiro fica no tipo.
 */
public sealed interface CardTypeFact extends DomainFact {

  record CardTypeAdded(Occurrence occurrence, String boardId, String name,
      String color, List<String> fields) implements CardTypeFact {

    public CardTypeAdded {
      fields = List.copyOf(fields);
    }

    @Override
    public String type() {
      return "card-type.added.v1";
    }
  }

  record CardTypeRenamed(Occurrence occurrence, String name)
      implements
        CardTypeFact {

    @Override
    public String type() {
      return "card-type.renamed.v1";
    }
  }

  record CardTypeRecolored(Occurrence occurrence, String color)
      implements
        CardTypeFact {

    @Override
    public String type() {
      return "card-type.recolored.v1";
    }
  }

  record CardTypeFieldsDefined(Occurrence occurrence, List<String> fields)
      implements
        CardTypeFact {

    public CardTypeFieldsDefined {
      fields = List.copyOf(fields);
    }

    @Override
    public String type() {
      return "card-type.fields-defined.v1";
    }
  }

  record CardTypeRemoved(Occurrence occurrence) implements CardTypeFact {

    @Override
    public String type() {
      return "card-type.removed.v1";
    }
  }
}
