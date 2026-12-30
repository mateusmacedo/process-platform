package dev.processplatform.process.graph.domain.model;

import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Campo que a pessoa preenche ao resolver uma etapa.
 *
 * <p>
 * NOTE: {@code type} é {@code text}, {@code long-text}, {@code number},
 * {@code date}, {@code choice}, {@code checkbox}, {@code list} ou
 * {@code group}; {@code fields} são os subcampos que o grupo repete em linhas
 * (ADR 0041) e é {@code null} nos demais; {@code file} é o que o campo de
 * arquivo ({@code file}, ADR 0053) aceita; {@code check} é a conferência por
 * API do campo de texto (ADR 0054) e pode faltar. {@code options} só existe na
 * escolha ({@code choice}) e é {@code null} nos demais. {@code itemType} é o
 * tipo dos itens da lista ({@code text}, {@code number} ou {@code date},
 * ADR 0041) e é {@code null} nos demais.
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
    String itemType, String visibleWhen, List<StepField> fields,
    FileRules file, FieldCheck check) {

  public static final String TEXT = "text";
  public static final String CHOICE = "choice";
  public static final String LIST = "list";
  public static final String GROUP = "group";
  public static final String FILE_TYPE = "file";
  private static final String NUMBER = "number";
  public static final Set<String> TYPES = Set.of(TEXT, "long-text",
      NUMBER, "date", CHOICE, "checkbox", LIST, GROUP, FILE_TYPE);
  public static final Set<String> SUBFIELD_TYPES = Set.of(TEXT, "long-text",
      NUMBER, "date", CHOICE, "checkbox", LIST, FILE_TYPE);
  public static final Set<String> ITEM_TYPES = Set.of(TEXT, NUMBER,
      "date");

  /** Quantos itens uma lista aceita (ADR 0041). */
  public static final int MAX_ITEMS = 100;

  /** Quantas linhas um grupo aceita (ADR 0041). */
  public static final int MAX_ROWS = 50;

  /** Quantos caracteres um texto da linha de um grupo aceita (ADR 0041). */
  public static final int MAX_ROW_TEXT = 200;

  /** Quantos subcampos um grupo declara. */
  public static final int MAX_GROUP_FIELDS = 10;

  public StepField {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(label, "label");
    Objects.requireNonNull(type, "type");
    options = options == null ? null : List.copyOf(options);
    visibleWhen = Names.isBlank(visibleWhen) ? null : visibleWhen;
    fields = GROUP.equals(type) && fields != null ? List.copyOf(fields) : null;
    file = FILE_TYPE.equals(type) ? file : null;
  }

  /** O campo sem conferência por API. */
  public StepField(String id, String label, String type, boolean required,
      List<String> options, String key, String initial, String itemType,
      String visibleWhen, List<StepField> fields, FileRules file) {
    this(id, label, type, required, options, key, initial, itemType,
        visibleWhen, fields, file, null);
  }

  /** O campo que não é de arquivo. */
  public StepField(String id, String label, String type, boolean required,
      List<String> options, String key, String initial, String itemType,
      String visibleWhen, List<StepField> fields) {
    this(id, label, type, required, options, key, initial, itemType,
        visibleWhen, fields, null);
  }

  /** O campo que não é grupo, sem subcampos. */
  public StepField(String id, String label, String type, boolean required,
      List<String> options, String key, String initial, String itemType,
      String visibleWhen) {
    this(id, label, type, required, options, key, initial, itemType,
        visibleWhen, null);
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
        itemType, visibleWhen, fields, file, check);
  }

  public StepField withKey(String newKey) {
    return new StepField(id, label, type, required, options, newKey,
        initial, itemType, visibleWhen, fields, file, check);
  }

  public StepField withInitial(String newInitial) {
    return new StepField(id, label, type, required, options, key,
        newInitial, itemType, visibleWhen, fields, file, check);
  }

  public StepField withItemType(String newItemType) {
    return new StepField(id, label, type, required, options, key, initial,
        newItemType, visibleWhen, fields, file, check);
  }

  public StepField withVisibleWhen(String newVisibleWhen) {
    return new StepField(id, label, type, required, options, key, initial,
        itemType, newVisibleWhen, fields, file, check);
  }

  public StepField withFields(List<StepField> newFields) {
    return new StepField(id, label, type, required, options, key, initial,
        itemType, visibleWhen, newFields, file, check);
  }

  public StepField withFile(FileRules newFile) {
    return new StepField(id, label, type, required, options, key, initial,
        itemType, visibleWhen, fields, newFile, check);
  }

  public StepField withCheck(FieldCheck newCheck) {
    return new StepField(id, label, type, required, options, key, initial,
        itemType, visibleWhen, fields, file, newCheck);
  }

  public boolean hasCheck() {
    return check != null;
  }

  public boolean isText() {
    return TEXT.equals(type);
  }

  /** O campo só aparece quando a regra dele é atendida. */
  public boolean hasVisibilityRule() {
    return visibleWhen != null;
  }

  public boolean isList() {
    return LIST.equals(type);
  }

  public boolean isGroup() {
    return GROUP.equals(type);
  }

  public boolean isFile() {
    return FILE_TYPE.equals(type);
  }

  /** Campo de arquivo sem tipo conhecido ou com o tamanho fora do limite. */
  public boolean lacksFileRules() {
    return isFile() && (file == null || !file.hasKnownTypes()
        || !file.hasValidSize());
  }

  /** Os subcampos do grupo; nenhum quando ele não os declara. */
  public List<StepField> subfields() {
    return fields == null ? List.of() : fields;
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
