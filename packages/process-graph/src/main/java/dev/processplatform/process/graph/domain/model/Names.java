package dev.processplatform.process.graph.domain.model;

import java.util.Locale;

/**
 * Comparação de nomes como o editor faz: sem espaços nas pontas e sem
 * diferença de maiúsculas.
 *
 * <p>
 * WHY: o {@code trim} do editor tira também o espaço sem quebra e os
 * separadores de linha do Unicode, que o {@link String#strip()} deixa; a
 * comparação precisa dar o mesmo resultado nos dois lados.
 */
public final class Names {

  private static final Locale PORTUGUESE = Locale.forLanguageTag("pt-BR");

  private Names() {
  }

  public static String trim(String value) {
    int start = 0;
    int end = value.length();
    while (start < end && isSpace(value.charAt(start))) {
      start++;
    }
    while (end > start && isSpace(value.charAt(end - 1))) {
      end--;
    }
    return value.substring(start, end);
  }

  public static boolean isBlank(String value) {
    return value == null || trim(value).isEmpty();
  }

  public static String key(String name) {
    return trim(name).toLowerCase(PORTUGUESE);
  }

  private static boolean isSpace(char c) {
    return c == '\t' || c == '\n' || c == '\u000B' || c == '\f' || c == '\r'
        || c == '\u00A0' || c == '\uFEFF' || c == '\u2028' || c == '\u2029'
        || Character.getType(c) == Character.SPACE_SEPARATOR;
  }
}
