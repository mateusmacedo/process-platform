package dev.processplatform.task.core.domain.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import dev.processplatform.process.graph.domain.model.CellAddress;
import dev.processplatform.process.graph.domain.model.FieldCheck;
import dev.processplatform.process.graph.domain.model.FileRules;
import dev.processplatform.process.graph.domain.model.FormVisibility;
import dev.processplatform.process.graph.domain.model.GroupCells;
import dev.processplatform.process.graph.domain.model.GroupSize;
import dev.processplatform.process.graph.domain.model.RowRules;
import dev.processplatform.process.graph.domain.model.StepField;
import dev.processplatform.process.graph.domain.model.StepInstance;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;
import dev.processplatform.task.core.TaskError;

/**
 * O que a pessoa pode fazer na etapa, como o {@code task.dispatched.v1} o
 * traz: o tipo do nó, como a etapa se resolve, as saídas que a escolha aceita,
 * as exceções que dá para acionar (cada uma interruptiva ou não), os campos a
 * preencher, na ordem da tela, e os valores com que eles começam.
 *
 * <p>
 * NOTE: as recusas usam os textos das do interpretador, que confere de novo
 * os tipos dos valores ao receber a decisão.
 *
 * <p>
 * NOTE: {@code initialValues} são os valores que o interpretador calculou
 * pelas expressões de valor inicial, pelo id do campo: o texto que o campo
 * mostra (o número vem como o texto dele), a marca da caixa ou, no campo de
 * lista, a lista dos textos dos itens. O campo sem valor calculado fica de
 * fora, e a pessoa pode alterar qualquer valor. {@code item} é o item do
 * "para cada" que a tarefa conclui, e falta nas demais (ADR 0041), e
 * {@code repetition}, a instância da etapa que se repete, como "3 de 5".
 * {@code description} é o texto que explica a tarefa, como o que desfazer na
 * tarefa de compensação (ADR 0043), e falta nas demais. {@code presentation}
 * é o assunto, as instruções e o resultado esperado do desenho.
 */
public record TaskForm(StepKind kind, Resolution resolution,
    List<Option> choices, List<ExceptionOption> exceptions,
    List<FormField> fields, Map<String, Object> initialValues,
    Optional<Item> item, Optional<String> description,
    TaskPresentation presentation, Optional<StepInstance> repetition) {

  private static final String CHOICE_EXPECTED = "Esta etapa pede a escolha"
      + " de um caminho.";
  private static final String NOTHING_TO_CHOOSE = "Esta etapa não tem"
      + " caminhos para escolher.";
  private static final String ONE_EXIT_ONLY = "Escolha um único caminho.";
  private static final String INVALID_EXIT = "Este caminho não existe nesta"
      + " etapa.";
  private static final String UNKNOWN_EXCEPTION = "Esta exceção não existe"
      + " nesta etapa.";
  private static final String NO_CHECK = "Este campo não tem conferência.";
  private static final String EMPTY_VALUE = "Informe o valor a conferir.";

  /**
   * Os tipos de nó que abrem tarefa: os que esperam uma pessoa e os que uma
   * pessoa resolve até a execução real deles (atividade automática,
   * mensagem, temporizador e espera por evento), a tarefa que desfaz uma etapa
   * concluída da execução cancelada e a tarefa avulsa, que quem conduz a
   * execução pediu e não está no desenho (ADR 0043).
   */
  public enum StepKind {
    TASK("task"),
    HUMAN_TASK("human-task"),
    APPROVAL("approval"),
    DECISION("decision"),
    INCLUSIVE_SPLIT("inclusive-split"),
    SUBPROCESS("subprocess"),
    AUTOMATED_TASK("automated-task"),
    SEND_MESSAGE("send-message"),
    TIMER("timer"),
    WAIT_EVENT("wait-event"),
    FOR_EACH("for-each"),
    COMPENSATION("compensation"),
    AD_HOC("ad-hoc");

    private final String value;

    StepKind(String value) {
      this.value = value;
    }

    public String value() {
      return value;
    }
  }

  /** Conclui e segue pela única saída, ou escolhe por onde seguir. */
  public enum Resolution {
    COMPLETE("complete"),
    CHOOSE("choose");

    private final String value;

    Resolution(String value) {
      this.value = value;
    }

    public String value() {
      return value;
    }
  }

  public enum FieldType {
    TEXT("text"),
    LONG_TEXT("long-text"),
    NUMBER("number"),
    DATE("date"),
    CHOICE("choice"),
    CHECKBOX("checkbox"),
    LIST("list"),
    GROUP("group"),
    FILE("file");

    private final String value;

    FieldType(String value) {
      this.value = value;
    }

    public String value() {
      return value;
    }
  }

  /** O tipo dos itens de um campo de lista (ADR 0041). */
  public enum ItemType {
    TEXT("text"),
    NUMBER("number"),
    DATE("date");

    private final String value;

    ItemType(String value) {
      this.value = value;
    }

    public String value() {
      return value;
    }
  }

  /** Quantos itens uma lista aceita (ADR 0041). */
  public static final int MAX_LIST_ITEMS = 100;

  /**
   * O item de um "para cada": a posição na lista da fonte, a partir de zero,
   * e o valor, texto ou número.
   */
  public record Item(int index, Object value) {

    public Item {
      if (index < 0) {
        throw new IllegalArgumentException("o item não tem posição negativa");
      }
      if (!(value instanceof String) && !(value instanceof Number)) {
        throw new IllegalArgumentException(
            "o valor do item não é texto nem número");
      }
    }
  }

  /** Uma saída ou uma exceção, pelo id no desenho e o nome na tela. */
  public record Option(String id, String name) {

    public Option {
      Texts.require(id, "o id da opção");
      Texts.require(name, "o nome da opção");
    }
  }

  /**
   * Uma exceção presa à etapa: acionar a interruptiva encerra a etapa; a não
   * interruptiva abre o caminho dela com a etapa ainda aberta.
   */
  public record ExceptionOption(String id, String name, boolean interrupting) {

    public ExceptionOption {
      Texts.require(id, "o id da exceção");
      Texts.require(name, "o nome da exceção");
    }
  }

  /**
   * Um campo da etapa. O rótulo pode ser vazio (a tela mostra "Campo N"), só
   * a lista de opções ({@code choice}) tem opções, só a lista
   * ({@code list}), e sempre, tem o tipo dos itens, e só o grupo
   * ({@code group}), e sempre, tem os subcampos que cada linha repete
   * (ADR 0041).
   *
   * <p>
   * NOTE: {@code visibleWhen} é a regra que mostra o campo (ADR 0019), e
   * {@code key}, o nome pelo qual as regras do formulário o citam; os dois só
   * vêm no formulário em que algum campo tem regra.
   */
  public record FormField(String id, String label, FieldType type,
      boolean required, List<String> options, Optional<ItemType> itemType,
      Optional<String> key, Optional<String> visibleWhen,
      List<FormField> fields, Optional<FileRules> file,
      Optional<FieldCheck> check) {

    public FormField {
      Texts.require(id, "o id do campo");
      Objects.requireNonNull(label, "label");
      Objects.requireNonNull(type, "type");
      Objects.requireNonNull(itemType, "itemType");
      options = List.copyOf(options);
      if (type != FieldType.CHOICE && !options.isEmpty()) {
        throw new IllegalArgumentException(
            "só o campo de lista de opções tem opções: " + id);
      }
      if ((type == FieldType.LIST) != itemType.isPresent()) {
        throw new IllegalArgumentException(
            "só o campo de lista, e sempre, tem o tipo dos itens: " + id);
      }
      key = Texts.optional(key);
      visibleWhen = Texts.optional(visibleWhen);
      fields = List.copyOf(fields);
      requireFileRules(id, type, file);
      Objects.requireNonNull(check, "check");
      if (check.isPresent() && type != FieldType.TEXT) {
        throw new IllegalArgumentException(
            "só o campo de texto tem conferência por API: " + id);
      }
      if ((type == FieldType.GROUP) == fields.isEmpty()) {
        throw new IllegalArgumentException(
            "só o grupo, e sempre, tem subcampos: " + id);
      }
    }

    /** O campo sem conferência por API. */
    public FormField(String id, String label, FieldType type, boolean required,
        List<String> options, Optional<ItemType> itemType,
        Optional<String> key, Optional<String> visibleWhen,
        List<FormField> fields, Optional<FileRules> file) {
      this(id, label, type, required, options, itemType, key, visibleWhen,
          fields, file, Optional.empty());
    }

    /** O campo que não é grupo, sem subcampos. */
    public FormField(String id, String label, FieldType type, boolean required,
        List<String> options, Optional<ItemType> itemType,
        Optional<String> key, Optional<String> visibleWhen,
        List<FormField> fields) {
      this(id, label, type, required, options, itemType, key, visibleWhen,
          fields, Optional.empty());
    }

    public FormField(String id, String label, FieldType type, boolean required,
        List<String> options, Optional<ItemType> itemType,
        Optional<String> key, Optional<String> visibleWhen) {
      this(id, label, type, required, options, itemType, key, visibleWhen,
          List.of());
    }

    /** O campo do formulário sem regra de exibição. */
    public FormField(String id, String label, FieldType type, boolean required,
        List<String> options, Optional<ItemType> itemType) {
      this(id, label, type, required, options, itemType, Optional.empty(),
          Optional.empty());
    }

    /** O campo que não é lista, sem tipo dos itens. */
    public FormField(String id, String label, FieldType type, boolean required,
        List<String> options) {
      this(id, label, type, required, options, Optional.empty());
    }

    private static void requireFileRules(String id, FieldType type,
        Optional<FileRules> file) {
      Objects.requireNonNull(file, "file");
      boolean valid = file.filter(
          rules -> rules.hasKnownTypes() && rules.hasValidSize()).isPresent();
      if (type == FieldType.FILE ? !valid : file.isPresent()) {
        throw new IllegalArgumentException(
            "só o campo de arquivo, e sempre, tem regras de arquivo válidas: "
                + id);
      }
    }

    /** O rótulo como a tela o mostra, pela posição quando está vazio. */
    String shownLabel(int position) {
      if (label.isBlank()) {
        return "Campo " + (position + 1);
      }
      return label;
    }
  }

  public TaskForm {
    Objects.requireNonNull(kind, "kind");
    Objects.requireNonNull(resolution, "resolution");
    choices = List.copyOf(choices);
    exceptions = List.copyOf(exceptions);
    fields = List.copyOf(fields);
    if (choices.isEmpty() == (resolution == Resolution.CHOOSE)) {
      throw new IllegalArgumentException(
          "a escolha precisa de saídas, e só ela as tem");
    }
    initialValues = initialsOf(fields, initialValues);
    Objects.requireNonNull(item, "item");
    description = Texts.optional(description);
    Objects.requireNonNull(presentation, "presentation");
    Objects.requireNonNull(repetition, "repetition");
  }

  /** O formulário de uma etapa que não se repete. */
  public TaskForm(StepKind kind, Resolution resolution, List<Option> choices,
      List<ExceptionOption> exceptions, List<FormField> fields,
      Map<String, Object> initialValues, Optional<Item> item,
      Optional<String> description, TaskPresentation presentation) {
    this(kind, resolution, choices, exceptions, fields, initialValues, item,
        description, presentation, Optional.empty());
  }

  /** O formulário sem assunto, instruções nem resultado esperado. */
  public TaskForm(StepKind kind, Resolution resolution, List<Option> choices,
      List<ExceptionOption> exceptions, List<FormField> fields,
      Map<String, Object> initialValues, Optional<Item> item,
      Optional<String> description) {
    this(kind, resolution, choices, exceptions, fields, initialValues, item,
        description, TaskPresentation.NONE);
  }

  /** O formulário sem descrição. */
  public TaskForm(StepKind kind, Resolution resolution, List<Option> choices,
      List<ExceptionOption> exceptions, List<FormField> fields,
      Map<String, Object> initialValues, Optional<Item> item) {
    this(kind, resolution, choices, exceptions, fields, initialValues, item,
        Optional.empty());
  }

  /** O formulário de uma etapa que não é item de um "para cada". */
  public TaskForm(StepKind kind, Resolution resolution, List<Option> choices,
      List<ExceptionOption> exceptions, List<FormField> fields,
      Map<String, Object> initialValues) {
    this(kind, resolution, choices, exceptions, fields, initialValues,
        Optional.empty());
  }

  private static Map<String, Object> initialsOf(List<FormField> fields,
      Map<String, Object> initialValues) {
    Objects.requireNonNull(initialValues, "initialValues");
    Set<String> fieldIds = new HashSet<>();
    for (FormField field : fields) {
      fieldIds.add(field.id());
    }
    Map<String, Object> initials = new LinkedHashMap<>();
    for (Map.Entry<String, Object> entry : initialValues.entrySet()) {
      if (!fieldIds.contains(entry.getKey())) {
        throw new IllegalArgumentException(
            "valor inicial de um campo que a etapa não tem: " + entry.getKey());
      }
      Object value = entry.getValue();
      if (value instanceof List<?> items && isListOfTexts(items)) {
        initials.put(entry.getKey(), List.copyOf(items));
      } else if (value instanceof String || value instanceof Boolean) {
        initials.put(entry.getKey(), value);
      } else {
        throw new IllegalArgumentException("o valor inicial não é texto,"
            + " marca nem lista de textos: " + entry.getKey());
      }
    }
    return Collections.unmodifiableMap(initials);
  }

  private static boolean isListOfTexts(List<?> items) {
    if (items.isEmpty() || items.size() > MAX_LIST_ITEMS) {
      return false;
    }
    for (Object item : items) {
      if (!(item instanceof String)) {
        return false;
      }
    }
    return true;
  }

  /**
   * A conferência de um valor que a pessoa acabou de digitar; recusa com
   * {@code invalid_input} o campo sem conferência, o valor vazio e o grande
   * demais.
   */
  public PendingCheck typedCheck(String fieldId, String value) {
    return typedCheck(Optional.empty(), fieldId, value);
  }

  /** A mesma conferência, também de um subcampo do grupo indicado. */
  public PendingCheck typedCheck(Optional<String> groupId, String fieldId,
      String value) {
    List<FormField> level = levelOf(groupId);
    for (int position = 0; position < level.size(); position++) {
      FormField field = level.get(position);
      if (field.id().equals(fieldId) && field.check().isPresent()) {
        String id = groupId.map(group -> group + "/" + fieldId).orElse(fieldId);
        return pendingCheck(field, id, field.shownLabel(position), value, false)
            .orElseThrow(() -> TaskError.invalidInput(EMPTY_VALUE));
      }
    }
    throw TaskError.invalidInput(NO_CHECK);
  }

  /**
   * Os campos com conferência que a decisão preenche, na ordem do formulário
   * (ADR 0054); quem aciona uma exceção não confere. Recebe a decisão já
   * aceita, sem os campos ocultos.
   */
  List<PendingCheck> pendingChecks(TaskDecision decision) {
    if (decision.action() == TaskDecision.Action.RAISE) {
      return List.of();
    }
    List<PendingCheck> pending = new ArrayList<>();
    for (int position = 0; position < fields.size(); position++) {
      FormField field = fields.get(position);
      Object value = decision.values().get(field.id());
      if (field.type() == FieldType.GROUP) {
        addCells(pending, field, field.shownLabel(position), value);
      } else if (field.check().isPresent()) {
        pendingCheck(field, field.id(), field.shownLabel(position), value,
            false).ifPresent(pending::add);
      }
    }
    return pending;
  }

  private static void addCells(List<PendingCheck> pending, FormField group,
      String groupLabel, Object value) {
    if (!(value instanceof List<?> rows)) {
      return;
    }
    for (int row = 0; row < rows.size(); row++) {
      if (!(rows.get(row) instanceof Map<?, ?> cells)) {
        continue;
      }
      for (int position = 0; position < group.fields().size(); position++) {
        FormField subfield = group.fields().get(position);
        if (subfield.check().isPresent()) {
          pendingCheck(subfield,
              CellAddress.of(group.id(), row + 1, subfield.id()),
              groupLabel + ", linha " + (row + 1) + ": "
                  + subfield.shownLabel(position),
              cells.get(subfield.id()), true).ifPresent(pending::add);
        }
      }
    }
  }

  private static Optional<PendingCheck> pendingCheck(FormField field,
      String id, String label, Object value, boolean cell) {
    if (value == null) {
      return Optional.empty();
    }
    if (!(value instanceof String text)) {
      throw TaskError.invalidInput("Corrija o valor do campo " + label + ".");
    }
    if (text.isBlank()) {
      return Optional.empty();
    }
    CheckedValue.require(text, label);
    return Optional.of(new PendingCheck(id, label,
        field.check().orElseThrow(), text, cell));
  }

  /** As regras do campo de arquivo com esse id; vazio para os demais. */
  public Optional<FileRules> fileRules(String fieldId) {
    return fileRules(Optional.empty(), fieldId);
  }

  /** As mesmas regras, também de um subcampo do grupo indicado. */
  public Optional<FileRules> fileRules(Optional<String> groupId,
      String fieldId) {
    return levelOf(groupId).stream().filter(field -> field.id().equals(fieldId))
        .findFirst().flatMap(FormField::file);
  }

  private List<FormField> levelOf(Optional<String> groupId) {
    if (groupId.isEmpty()) {
      return fields;
    }
    return fields.stream()
        .filter(field -> field.type() == FieldType.GROUP
            && field.id().equals(groupId.get()))
        .findFirst().map(FormField::fields).orElse(List.of());
  }

  /**
   * Diz se a decisão encerra a etapa: toda conclusão e escolha, e a exceção
   * interruptiva; a exceção não interruptiva deixa a etapa aberta.
   */
  boolean endsStep(TaskDecision decision) {
    if (decision.action() != TaskDecision.Action.RAISE) {
      return true;
    }
    String raised = decision.exception().orElseThrow();
    for (ExceptionOption exception : exceptions) {
      if (exception.id().equals(raised)) {
        return exception.interrupting();
      }
    }
    return true;
  }

  /**
   * A decisão que vale para a etapa: sem os valores dos campos ocultos, que
   * também não são cobrados (ADR 0019). Recusa com {@code invalid_input} a que
   * a etapa não aceita.
   */
  TaskDecision accept(TaskDecision decision, ExpressionEngine expressions) {
    List<StepField> steps = StepFields.of(fields);
    Set<String> hidden = HiddenFields.of(steps, decision.values(), expressions);
    TaskDecision accepted = decision.without(hidden);
    Function<StepField, RowRules> rows = group -> RowRules.ALL;
    if (steps.stream().anyMatch(StepField::isGroup)) {
      rows = FormVisibility.read(steps, accepted.values(), expressions)::rowsOf;
      accepted = accepted.withValues(
          GroupCells.withoutHidden(steps, accepted.values(), expressions));
    }
    FileFields.requireAvailable(fields, accepted.values());
    check(accepted, hidden, rows);
    requireSize(steps, accepted.values());
    return accepted;
  }

  private static void requireSize(List<StepField> steps,
      Map<String, Object> values) {
    StepField oversized = GroupSize.firstOversized(steps, values);
    if (oversized != null) {
      String message = "O grupo " + oversized.label() + " tem dados demais.";
      throw TaskError.invalidInput(message,
          List.of(new TaskError.Field(oversized.id(), message)));
    }
  }

  private void check(TaskDecision decision, Set<String> hidden,
      Function<StepField, RowRules> rows) {
    Optional<AnswerCheck.Refusal> refusal = switch (decision.action()) {
      case COMPLETE -> completing(decision, hidden, rows);
      case CHOOSE -> choosing(decision, hidden, rows);
      case RAISE -> raising(decision).map(AnswerCheck.Refusal::new);
    };
    if (refusal.isPresent()) {
      throw TaskError.invalidInput(refusal.get().message(),
          refusal.get().fields());
    }
  }

  private Optional<AnswerCheck.Refusal> completing(TaskDecision decision,
      Set<String> hidden, Function<StepField, RowRules> rows) {
    if (resolution != Resolution.COMPLETE) {
      return Optional.of(new AnswerCheck.Refusal(CHOICE_EXPECTED));
    }
    return AnswerCheck.refusal(StepFields.of(fields), decision.values(),
        hidden, rows);
  }

  private Optional<AnswerCheck.Refusal> choosing(TaskDecision decision,
      Set<String> hidden, Function<StepField, RowRules> rows) {
    if (resolution != Resolution.CHOOSE) {
      return Optional.of(new AnswerCheck.Refusal(NOTHING_TO_CHOOSE));
    }
    boolean many = decision.exits().size() > 1;
    if (many && kind != StepKind.INCLUSIVE_SPLIT) {
      return Optional.of(new AnswerCheck.Refusal(ONE_EXIT_ONLY));
    }
    for (String exit : decision.exits()) {
      if (!has(choices, exit)) {
        return Optional.of(new AnswerCheck.Refusal(INVALID_EXIT));
      }
    }
    return AnswerCheck.refusal(StepFields.of(fields), decision.values(),
        hidden, rows);
  }

  private Optional<String> raising(TaskDecision decision) {
    String raised = decision.exception().orElseThrow();
    for (ExceptionOption exception : exceptions) {
      if (exception.id().equals(raised)) {
        return Optional.empty();
      }
    }
    return Optional.of(UNKNOWN_EXCEPTION);
  }

  private static boolean has(List<Option> options, String id) {
    for (Option option : options) {
      if (option.id().equals(id)) {
        return true;
      }
    }
    return false;
  }
}
