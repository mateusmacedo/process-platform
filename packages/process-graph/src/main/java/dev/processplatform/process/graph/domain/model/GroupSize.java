package dev.processplatform.process.graph.domain.model;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

/**
 * O tamanho de um grupo preenchido, como JSON em UTF-8, e o teto dele.
 *
 * <p>
 * WHY: o item da tarefa e o da execução têm 400 KB no DynamoDB, e 50 linhas
 * com listas passam disso.
 *
 * <p>
 * INVARIANT: só as bordas dos pedidos chamam esta conferência, nunca o
 * interpretador: uma decisão já aceita não pode virar recusa na repetição do
 * histórico.
 */
public final class GroupSize {

  public static final int MAX_BYTES = 100 * 1024;

  private static final long DELIMITERS = 2;
  private static final int ESCAPED_CONTROL = 6;
  private static final String SHORT_ESCAPES = "\"\\\n\t\r\b\f";

  private GroupSize() {
  }

  /** Se o valor de um grupo passa do teto. */
  public static boolean exceeds(Object value) {
    return bytesOf(value) > MAX_BYTES;
  }

  /** O primeiro grupo acima do teto, ou {@code null} sem nenhum. */
  public static StepField firstOversized(List<StepField> fields,
      Map<String, Object> values) {
    for (StepField field : fields) {
      if (field.isGroup() && exceeds(values.get(field.id()))) {
        return field;
      }
    }
    return null;
  }

  static long bytesOf(Object value) {
    if (value instanceof String text) {
      return textBytes(text);
    }
    if (value instanceof List<?> items) {
      long total = DELIMITERS + Math.max(0, items.size() - 1);
      for (Object item : items) {
        total += bytesOf(item);
      }
      return total;
    }
    if (value instanceof Map<?, ?> members) {
      long total = DELIMITERS + Math.max(0, members.size() - 1);
      for (Map.Entry<?, ?> member : members.entrySet()) {
        total += textBytes(String.valueOf(member.getKey())) + 1
            + bytesOf(member.getValue());
      }
      return total;
    }
    return String.valueOf(value).length();
  }

  private static long textBytes(String text) {
    long total = DELIMITERS + text.getBytes(StandardCharsets.UTF_8).length;
    for (int position = 0; position < text.length(); position++) {
      char written = text.charAt(position);
      if (SHORT_ESCAPES.indexOf(written) >= 0) {
        total += 1;
      } else if (written < ' ') {
        total += ESCAPED_CONTROL - 1;
      }
    }
    return total;
  }
}
