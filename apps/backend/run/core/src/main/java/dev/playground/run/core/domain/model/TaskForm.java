package dev.playground.run.core.domain.model;

import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * O que a pessoa pode fazer numa etapa que a espera, como o
 * {@code task.dispatched.v1} leva ao {@code task}: o tipo do nó, como a etapa
 * se resolve, as saídas que a escolha aceita, as exceções que dá para acionar,
 * os campos a preencher, na ordem da tela, e os valores com que eles começam.
 *
 * <p>
 * NOTE: {@code initialValues} são os valores que o interpretador calculou
 * pelas expressões de valor inicial, pelo id do campo: o texto que o campo
 * mostra (o número vem como o texto dele) ou a marca da caixa. O campo sem
 * valor calculado fica de fora.
 */
public record TaskForm(StepKind kind, Resolution resolution,
    List<Option> choices, List<ExceptionOption> exceptions,
    List<FormField> fields, Map<String, Object> initialValues) {

  /**
   * Os tipos de nó que abrem etapa para uma pessoa.
   *
   * <p>
   * NOTE: a atividade automática, o envio de mensagem, o temporizador e a
   * espera por evento também são resolvidos por uma pessoa até existir a
   * execução real deles (entregas 06 e 07).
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
}
