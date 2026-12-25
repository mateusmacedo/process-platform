package dev.processplatform.process.graph.domain.model;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * O tipo do valor de uma propriedade de correlação na execução: um valor
 * simples ({@code simple}) ou os campos de uma estrutura declarada
 * ({@code structure}).
 *
 * <p>
 * NOTE: sem nenhum dos dois, a propriedade não declara tipo, e serve qualquer
 * texto, número ou verdadeiro/falso.
 */
public record RunKeyType(ActivityField.Type simple,
    List<ActivityField> structure) {

  /** O tipo da propriedade que não declara um. */
  public static final RunKeyType ANY = new RunKeyType(null, List.of());

  private static final Map<String, ActivityField.Type> SIMPLE_TYPES = Map.of(
      "text", ActivityField.Type.TEXT, "number", ActivityField.Type.NUMBER,
      "date", ActivityField.Type.DATE, "boolean", ActivityField.Type.BOOLEAN);
  private static final List<ActivityField.Type> UNTYPED = List.of(
      ActivityField.Type.TEXT, ActivityField.Type.NUMBER,
      ActivityField.Type.BOOLEAN);

  public RunKeyType {
    structure = List.copyOf(structure);
  }

  /** O tipo simples com o nome que o documento grava. */
  public static Optional<ActivityField.Type> simpleOf(String written) {
    return Optional.ofNullable(written).map(SIMPLE_TYPES::get);
  }

  /** O tipo escrito na propriedade: o simples ou o da estrutura com o id. */
  static RunKeyType of(CorrelationProperty property,
      Declarations declarations) {
    String written = RunStep.filled(property.type());
    Optional<ActivityField.Type> simple = simpleOf(written);
    if (simple.isPresent()) {
      return new RunKeyType(simple.get(), List.of());
    }
    return declarations.item(written)
        .map(item -> new RunKeyType(null, item.properties())).orElse(ANY);
  }

  /**
   * O valor extraído no tipo da propriedade, ou {@code null} quando falta, está
   * em branco ou não serve.
   */
  Object fit(Object value) {
    Object fitted = structure.isEmpty() ? simple(value) : structured(value);
    boolean blank = fitted instanceof String text && Names.isBlank(text);
    return blank ? null : fitted;
  }

  private Object simple(Object value) {
    if (simple != null) {
      return PayloadValues.fit(simple, List.of(), value);
    }
    for (ActivityField.Type type : UNTYPED) {
      Object fitted = PayloadValues.fit(type, List.of(), value);
      if (fitted != null) {
        return fitted;
      }
    }
    return null;
  }

  private Object structured(Object value) {
    if (!(value instanceof Map<?, ?> members)) {
      return null;
    }
    Map<String, Object> fitted = new LinkedHashMap<>();
    for (ActivityField field : structure) {
      Object raw = members.get(field.name());
      Object kept = PayloadValues.fit(field, raw);
      if (kept != null) {
        fitted.put(field.name(), kept);
      } else if (raw != null || field.required()) {
        return null;
      }
    }
    return fitted.isEmpty() ? null : Collections.unmodifiableMap(fitted);
  }
}
