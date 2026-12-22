package dev.processplatform.board.core.domain.model;

import java.util.Objects;
import java.util.Optional;

import dev.processplatform.board.core.BoardError;

/**
 * Os cartões que o gatilho do vínculo aceita pelo tipo: qualquer um
 * ({@code any}), só os do tipo padrão, sem tipo do catálogo
 * ({@code default}), ou só os de um tipo do catálogo do quadro
 * ({@code catalog}).
 */
public record CardTypeMatch(Kind kind, Optional<CardTypeId> type) {

  public enum Kind {
    ANY("any"),
    DEFAULT("default"),
    CATALOG("catalog");

    private final String value;

    Kind(String value) {
      this.value = value;
    }

    public String value() {
      return value;
    }

    /** O filtro com esse nome; o nome desconhecido é entrada inválida. */
    public static Kind of(String value) {
      for (Kind kind : values()) {
        if (kind.value.equals(value)) {
          return kind;
        }
      }
      throw BoardError.invalidInput(
          "O filtro de tipo do vínculo é any, default ou catalog");
    }
  }

  public CardTypeMatch {
    Objects.requireNonNull(kind, "kind");
    Objects.requireNonNull(type, "type");
    if (kind == Kind.CATALOG && type.isEmpty()) {
      throw BoardError.invalidInput(
          "O filtro catalog precisa do tipo de cartão do catálogo do quadro");
    }
    if (kind != Kind.CATALOG && type.isPresent()) {
      throw BoardError.invalidInput(
          "Só o filtro catalog leva o tipo de cartão do catálogo do quadro");
    }
  }

  public static CardTypeMatch any() {
    return new CardTypeMatch(Kind.ANY, Optional.empty());
  }

  public static CardTypeMatch standard() {
    return new CardTypeMatch(Kind.DEFAULT, Optional.empty());
  }

  public static CardTypeMatch of(CardTypeId type) {
    return new CardTypeMatch(Kind.CATALOG, Optional.of(type));
  }

  /** Diz se o cartão do tipo {@code cardType} passa pelo filtro. */
  public boolean accepts(Optional<CardTypeId> cardType) {
    return switch (kind) {
      case ANY -> true;
      case DEFAULT -> cardType.isEmpty();
      case CATALOG -> type.equals(cardType);
    };
  }

  /** O filtro de um tipo só, que vence o de qualquer tipo na mesma coluna. */
  public boolean isSpecific() {
    return kind != Kind.ANY;
  }
}
