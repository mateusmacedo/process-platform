package dev.playground.board.core.domain.model;

import dev.playground.board.core.BoardError;
import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

final class Text {

  private static final Pattern ACCENTS = Pattern.compile("\\p{M}+");

  private Text() {
  }

  static String required(String value, String message) {
    String text = value == null ? "" : value.strip();
    if (text.isEmpty()) {
      throw BoardError.invalidInput(message);
    }
    return text;
  }

  static String optional(String value) {
    if (value == null) {
      return "";
    }
    return value.strip();
  }

  /**
   * O texto para comparar nomes: sem espaços nas pontas, sem acentos e em
   * minúsculas, como o painel compara.
   */
  static String key(String value) {
    String decomposed = Normalizer.normalize(optional(value),
        Normalizer.Form.NFD);
    String withoutAccents = ACCENTS.matcher(decomposed).replaceAll("");
    return withoutAccents.toLowerCase(Locale.ROOT);
  }
}
