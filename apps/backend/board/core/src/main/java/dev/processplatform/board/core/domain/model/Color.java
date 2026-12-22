package dev.processplatform.board.core.domain.model;

import dev.processplatform.board.core.BoardError;

/** Cor de uma etiqueta ou de um tipo de cartão, com o nome que o painel usa. */
public enum Color {
  DANGER("danger"),
  WARNING("warning"),
  SUCCESS("success"),
  INFO("info"),
  PRIMARY("primary"),
  SECONDARY("secondary");

  private final String value;

  Color(String value) {
    this.value = value;
  }

  public String value() {
    return value;
  }

  public static Color of(String value) {
    for (Color color : values()) {
      if (color.value.equals(value)) {
        return color;
      }
    }
    throw BoardError.invalidInput("Cor desconhecida: " + value);
  }
}
