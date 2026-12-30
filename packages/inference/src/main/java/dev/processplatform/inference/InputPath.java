package dev.processplatform.inference;

import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Lê um valor da entrada pelo caminho dele, com pontos e a posição nas listas,
 * como {@code selection.nodeId} e {@code answers.0.answer}.
 */
final class InputPath {

  private InputPath() {
  }

  /**
   * Se cada caminho da entrada contém o trecho ligado a ele, sem diferença de
   * maiúsculas.
   */
  static boolean matches(Map<String, Object> input, Map<String, String> when) {
    for (Map.Entry<String, String> condition : when.entrySet()) {
      String text = textAt(input, condition.getKey());
      if (!lower(text).contains(lower(condition.getValue()))) {
        return false;
      }
    }
    return true;
  }

  private static String lower(String text) {
    return text.toLowerCase(Locale.ROOT);
  }

  /** O texto que está no caminho; vazio quando não há nada nele. */
  static String textAt(Map<String, Object> input, String path) {
    Object current = input;
    for (String name : path.split("\\.")) {
      current = childOf(current, name);
    }
    return current == null ? "" : String.valueOf(current);
  }

  private static Object childOf(Object parent, String name) {
    if (parent instanceof Map<?, ?> map) {
      return map.get(name);
    }
    if (parent instanceof List<?> list && name.matches("\\d{1,4}")) {
      int index = Integer.parseInt(name);
      return index < list.size() ? list.get(index) : null;
    }
    return null;
  }
}
