package dev.processplatform.process.graph.domain.model;

import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Campo que a pessoa preenche ao resolver uma etapa.
 *
 * <p>
 * NOTE: {@code type} é {@code text}, {@code long-text}, {@code number},
 * {@code date}, {@code choice}, {@code checkbox} ou {@code list};
 * {@code options} só existe na escolha ({@code choice}) e é {@code null} nos
 * demais. {@code itemType} é o tipo dos itens da lista ({@code text},
 * {@code number} ou {@code date}, ADR 0041) e é {@code null} nos demais.
 * {@code key} (nome nas expressões), {@code initial} (expressão do valor
 * inicial) e {@code visibleWhen} (regra que diz quando o campo aparece,
 * ADR 0019) podem faltar.
 *
 * <p>
 * INVARIANT: a regra em branco é a mesma coisa que nenhuma, e fica
 * {@code null}: assim o desenho sem regra tem um só resumo de versão e uma só
 * forma gravada.
 */
public record StepField(String id, String label, String type,
    boolean required, List<String> options, String key, String initial,
    String itemType, String visibleWhen) {

  public static final String CHOICE = "choice";
  public static final String LIST = "list";
  public static final Set<String> TYPES = Set.of("text", "long-text",
      "number", "date", CHOICE, "checkbox", LIST);
  public static final Set<String> ITEM_TYPES = Set.of("text", "number",
      "date");

  /** Quantos itens uma lista aceita (ADR 0041). */
  public static final int MAX_ITEMS = 100;

  public StepField {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(label, "label");
    Objects.requireNonNull(type, "type");
    options = options == null ? null : List.copyOf(options);
    visibleWhen = Names.isBlank(visibleWhen) ? null : visibleWhen;
  }

  /** O campo sem regra, que aparece sempre. */
  public StepField(String id, String label, String type, boolean required,
      List<String> options, String key, String initial, String itemType) {
    this(id, label, type, required, options, key, initial, itemType, null);
  }

  /** O campo que não é lista, sem tipo de item. */
  public StepField(String id, String label, String type, boolean required,
      List<String> options, String key, String initial) {
    this(id, label, type, required, options, key, initial, null);
  }

  public static StepField of(String id, String label, String type) {
    return new StepField(id, label, type, false, null, null, null);
  }

  public StepField withOptions(List<String> newOptions) {
    return new StepField(id, label, type, required, newOptions, key, initial,
        itemType, visibleWhen);
  }

  public StepField withKey(String newKey) {
    return new StepField(id, label, type, required, options, newKey,
        initial, itemType, visibleWhen);
  }

  public StepField withInitial(String newInitial) {
    return new StepField(id, label, type, required, options, key,
        newInitial, itemType, visibleWhen);
  }

  public StepField withItemType(String newItemType) {
    return new StepField(id, label, type, required, options, key, initial,
        newItemType, visibleWhen);
  }

  public StepField withVisibleWhen(String newVisibleWhen) {
    return new StepField(id, label, type, required, options, key, initial,
        itemType, newVisibleWhen);
  }

  /** O campo só aparece quando a regra dele é atendida. */
  public boolean hasVisibilityRule() {
    return visibleWhen != null;
  }

  public boolean isList() {
    return LIST.equals(type);
  }

  /** Lista sem um tipo de item conhecido: o valor dela não tem como ser lido. */
  public boolean lacksItemType() {
    return isList() && (itemType == null || !ITEM_TYPES.contains(itemType));
  }

  /**
   * Nome do campo nas mensagens: o rótulo ou, vazio, "Campo N" pela posição a
   * partir de 1.
   */
  public String nameAt(int position) {
    String name = Names.trim(label);
    return name.isEmpty() ? "Campo " + position : name;
  }

  /** Escolha sem nenhuma opção escrita: o campo nunca recebe valor. */
  public boolean lacksOptions() {
    if (!CHOICE.equals(type)) {
      return false;
    }
    for (String option : options == null ? List.<String>of() : options) {
      if (!Names.trim(option).isEmpty()) {
        return false;
      }
    }
    return true;
  }
}
