package dev.processplatform.process.adapters.in.rest;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * A forma dos valores no JSON da simulação: os enums em minúsculas com hífen
 * e os números sem a parte decimal quando são inteiros, também dentro de uma
 * lista, das linhas de um grupo e da referência de um arquivo.
 *
 * <p>
 * NOTE: o núcleo guarda cada número como {@code double}; sem o ajuste,
 * {@code 1500} sairia como {@code 1500.0}, que o painel mostraria assim.
 */
final class SimulationValues {

  private static final double MAX_SAFE_INTEGER = 9_007_199_254_740_991d;

  private SimulationValues() {
  }

  /** {@code NOT_STARTED} vira {@code not-started}; sem valor, {@code null}. */
  static String name(Enum<?> value) {
    if (value == null) {
      return null;
    }
    return value.name().toLowerCase(Locale.ROOT).replace('_', '-');
  }

  static Map<String, Object> values(Map<String, Object> values) {
    Map<String, Object> shown = new LinkedHashMap<>();
    values.forEach((key, value) -> shown.put(key, value(value)));
    return shown;
  }

  static Object value(Object value) {
    if (value instanceof Double number && isWhole(number)) {
      return number.longValue();
    }
    if (value instanceof List<?> items) {
      List<Object> shown = new ArrayList<>();
      for (Object item : items) {
        shown.add(value(item));
      }
      return shown;
    }
    if (value instanceof Map<?, ?> members) {
      Map<Object, Object> shown = new LinkedHashMap<>();
      members.forEach((key, member) -> shown.put(key, value(member)));
      return shown;
    }
    return value;
  }

  private static boolean isWhole(double number) {
    return Math.abs(number) <= MAX_SAFE_INTEGER && number == Math.rint(number);
  }
}
