package dev.processplatform.board.core.domain.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Os valores dos campos de um cartão, pelo nome do campo: texto (também a data
 * e a opção), número decimal ou sim ou não. Campo sem valor fica ausente,
 * nunca nulo (ADR 0035).
 */
public record CardFieldValues(Map<String, Object> values) {

  public CardFieldValues {
    Map<String, Object> normalized = new TreeMap<>();
    for (Map.Entry<String, Object> entry : values.entrySet()) {
      Objects.requireNonNull(entry.getValue(), entry.getKey());
      normalized.put(entry.getKey(), FieldValue.normalized(entry.getValue()));
    }
    values = Collections.unmodifiableMap(normalized);
  }

  public static CardFieldValues none() {
    return new CardFieldValues(Map.of());
  }

  public boolean isEmpty() {
    return values.isEmpty();
  }

  /** Só os valores dos campos que o tipo tem; o resto sai. */
  public CardFieldValues restrictedTo(CardFields fields) {
    Map<String, Object> kept = new TreeMap<>();
    for (Map.Entry<String, Object> entry : values.entrySet()) {
      if (fields.find(entry.getKey()).isPresent()) {
        kept.put(entry.getKey(), entry.getValue());
      }
    }
    return new CardFieldValues(kept);
  }

  /** Os nomes dos campos que ganharam, perderam ou trocaram de valor. */
  public List<String> changedFrom(CardFieldValues before) {
    Set<String> names = new TreeSet<>(values.keySet());
    names.addAll(before.values().keySet());
    List<String> changed = new ArrayList<>();
    for (String name : names) {
      if (!Objects.equals(values.get(name), before.values().get(name))) {
        changed.add(name);
      }
    }
    return changed;
  }
}
