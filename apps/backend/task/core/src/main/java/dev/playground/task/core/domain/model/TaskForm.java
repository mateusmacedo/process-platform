package dev.playground.task.core.domain.model;

import dev.playground.task.core.TaskError;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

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
 * mostra (o número vem como o texto dele) ou a marca da caixa. O campo sem
 * valor calculado fica de fora, e a pessoa pode alterar qualquer valor.
 */
public record TaskForm(StepKind kind, Resolution resolution,
    List<Option> choices, List<ExceptionOption> exceptions,
    List<FormField> fields, Map<String, Object> initialValues) {

  private static final String CHOICE_EXPECTED = "Esta etapa pede a escolha"
      + " de um caminho.";
  private static final String NOTHING_TO_CHOOSE = "Esta etapa não tem"
      + " caminhos para escolher.";
  private static final String ONE_EXIT_ONLY = "Escolha um único caminho.";
  private static final String INVALID_EXIT = "Este caminho não existe nesta"
      + " etapa.";
  private static final String UNKNOWN_EXCEPTION = "Esta exceção não existe"
      + " nesta etapa.";

  /**
   * Os tipos de nó que abrem tarefa: os que esperam uma pessoa e os que uma
   * pessoa resolve até a execução real deles (atividade automática,
   * mensagem, temporizador e espera por evento).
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
    WAIT_EVENT("wait-event");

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
    CHECKBOX("checkbox");

    private final String value;

    FieldType(String value) {
      this.value = value;
    }

    public String value() {
      return value;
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
   * Um campo da etapa. O rótulo pode ser vazio (a tela mostra "Campo N"), e só
   * o tipo lista tem opções.
   */
  public record FormField(String id, String label, FieldType type,
      boolean required, List<String> options) {

    public FormField {
      Texts.require(id, "o id do campo");
      Objects.requireNonNull(label, "label");
      Objects.requireNonNull(type, "type");
      options = List.copyOf(options);
      if (type != FieldType.CHOICE && !options.isEmpty()) {
        throw new IllegalArgumentException(
            "só o campo de lista tem opções: " + id);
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
  }

  private static Map<String, Object> initialsOf(List<FormField> fields,
      Map<String, Object> initialValues) {
    Objects.requireNonNull(initialValues, "initialValues");
    Set<String> fieldIds = new HashSet<>();
    for (FormField field : fields) {
      fieldIds.add(field.id());
    }
    for (Map.Entry<String, Object> entry : initialValues.entrySet()) {
      if (!fieldIds.contains(entry.getKey())) {
        throw new IllegalArgumentException(
            "valor inicial de um campo que a etapa não tem: " + entry.getKey());
      }
      Object value = entry.getValue();
      if (!(value instanceof String) && !(value instanceof Boolean)) {
        throw new IllegalArgumentException(
            "o valor inicial não é texto nem marca: " + entry.getKey());
      }
    }
    return Collections.unmodifiableMap(new LinkedHashMap<>(initialValues));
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

  /** Recusa com {@code invalid_input} a decisão que a etapa não aceita. */
  void check(TaskDecision decision) {
    Optional<String> refusal = switch (decision.action()) {
      case COMPLETE -> completing(decision);
      case CHOOSE -> choosing(decision);
      case RAISE -> raising(decision);
    };
    if (refusal.isPresent()) {
      throw TaskError.invalidInput(refusal.get());
    }
  }

  private Optional<String> completing(TaskDecision decision) {
    if (resolution != Resolution.COMPLETE) {
      return Optional.of(CHOICE_EXPECTED);
    }
    return missingField(decision.values());
  }

  private Optional<String> choosing(TaskDecision decision) {
    if (resolution != Resolution.CHOOSE) {
      return Optional.of(NOTHING_TO_CHOOSE);
    }
    boolean many = decision.exits().size() > 1;
    if (many && kind != StepKind.INCLUSIVE_SPLIT) {
      return Optional.of(ONE_EXIT_ONLY);
    }
    for (String exit : decision.exits()) {
      if (!has(choices, exit)) {
        return Optional.of(INVALID_EXIT);
      }
    }
    return missingField(decision.values());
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

  private Optional<String> missingField(Map<String, Object> values) {
    for (int position = 0; position < fields.size(); position++) {
      FormField field = fields.get(position);
      if (field.required() && values.get(field.id()) == null) {
        return Optional
            .of("Preencha o campo " + field.shownLabel(position) + ".");
      }
    }
    return Optional.empty();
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
