package dev.processplatform.run.core.domain.model;

import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

import dev.processplatform.process.graph.domain.model.FieldCheck;
import dev.processplatform.process.graph.domain.model.FileRules;
import dev.processplatform.process.graph.domain.model.StepInstance;

/**
 * O que a pessoa pode fazer numa etapa que a espera, como o
 * {@code task.dispatched.v1} leva ao {@code task}: o tipo do nó, como a etapa
 * se resolve, as saídas que a escolha aceita, as exceções que dá para acionar,
 * os campos a preencher, na ordem da tela, e os valores com que eles começam.
 *
 * <p>
 * NOTE: {@code initialValues} são os valores que o interpretador calculou
 * pelas expressões de valor inicial, pelo id do campo: o texto que o campo
 * mostra (o número vem como o texto dele), a marca da caixa ou, no campo de
 * lista, a lista dos textos dos itens. O campo sem valor calculado fica de
 * fora. {@code item} é o item do "para cada" que a tarefa conclui, e falta
 * nas demais etapas (ADR 0041). {@code description} é o texto que explica a
 * tarefa, como o que desfazer na tarefa de compensação (ADR 0043), e falta
 * nas demais. {@code briefing} é o que a pessoa lê além do formulário, só na
 * tarefa humana e na aprovação ({@link TaskBriefing#NONE} nas demais).
 * {@code repetition} é a instância da etapa que se repete, e falta nas demais.
 */
public record TaskForm(StepKind kind, Resolution resolution,
    List<Option> choices, List<ExceptionOption> exceptions,
    List<FormField> fields, Map<String, Object> initialValues,
    Optional<Item> item, Optional<String> description,
    TaskBriefing briefing, Optional<StepInstance> repetition) {

  /**
   * Os tipos de nó que abrem etapa para uma pessoa.
   *
   * <p>
   * NOTE: o temporizador e a espera por evento abrem etapa para uma pessoa só
   * nas versões da semântica 1, e a atividade automática e o envio de
   * mensagem, só até a semântica 2; a partir da 3, o worker de atividades os
   * executa (ADR 0044), e o tipo aparece aqui no formulário do incidente da
   * atividade. A compensação é a tarefa que desfaz uma etapa concluída da
   * execução cancelada, e a avulsa, a que quem conduz a execução pediu e que
   * não está no desenho (ADR 0043).
   */
  public enum StepKind {
    TASK("task"),
    HUMAN_TASK("human-task"),
    APPROVAL("approval"),
    DECISION("decision"),
    INCLUSIVE_SPLIT("inclusive-split"),
    SUBPROCESS("subprocess"),
    AUTOMATED_TASK("automated-task"),
    SCRIPT_TASK("script-task"),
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

  /** Uma saída, pelo id no desenho e o nome na tela. */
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
   * (ADR 0041). Só o campo de arquivo ({@code file}), e sempre, diz os tipos
   * e o tamanho que aceita (ADR 0053).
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
      if ((type == FieldType.GROUP) == fields.isEmpty()) {
        throw new IllegalArgumentException(
            "só o grupo, e sempre, tem subcampos: " + id);
      }
      Objects.requireNonNull(check, "check");
      if (check.isPresent() && type != FieldType.TEXT) {
        throw new IllegalArgumentException(
            "só o campo de texto tem conferência por API: " + id);
      }
      Objects.requireNonNull(file, "file");
      if ((type == FieldType.FILE) != file.isPresent()) {
        throw new IllegalArgumentException(
            "só o campo de arquivo, e sempre, diz o que aceita: " + id);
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

    /** O campo que não é de arquivo. */
    public FormField(String id, String label, FieldType type, boolean required,
        List<String> options, Optional<ItemType> itemType,
        Optional<String> key, Optional<String> visibleWhen,
        List<FormField> fields) {
      this(id, label, type, required, options, itemType, key, visibleWhen,
          fields, Optional.empty());
    }

    /** O campo que não é grupo, sem subcampos. */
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
    Objects.requireNonNull(briefing, "briefing");
    Objects.requireNonNull(repetition, "repetition");
  }

  /** O formulário de uma etapa que não se repete. */
  public TaskForm(StepKind kind, Resolution resolution, List<Option> choices,
      List<ExceptionOption> exceptions, List<FormField> fields,
      Map<String, Object> initialValues, Optional<Item> item,
      Optional<String> description, TaskBriefing briefing) {
    this(kind, resolution, choices, exceptions, fields, initialValues, item,
        description, briefing, Optional.empty());
  }

  /** O formulário sem nada a ler além dele. */
  public TaskForm(StepKind kind, Resolution resolution, List<Option> choices,
      List<ExceptionOption> exceptions, List<FormField> fields,
      Map<String, Object> initialValues, Optional<Item> item,
      Optional<String> description) {
    this(kind, resolution, choices, exceptions, fields, initialValues, item,
        description, TaskBriefing.NONE);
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
}
