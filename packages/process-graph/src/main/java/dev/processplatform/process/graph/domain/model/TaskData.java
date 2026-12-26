package dev.processplatform.process.graph.domain.model;

import java.util.List;
import java.util.Objects;

/**
 * Os dados do processo que a pessoa vê, só para ler, na tarefa humana e na
 * aprovação: o que estava no escopo da etapa quando a tarefa abriu.
 *
 * <p>
 * NOTE: o retrato basta sozinho: cada etapa vem com o endereço e o nome, e
 * cada campo com o rótulo e o tipo, porque quem mostra a tarefa não tem o
 * desenho da versão. {@code inputs} são as entradas do subprocesso dono do
 * nível. A etapa sem dado fica de fora.
 */
public record TaskData(List<Step> steps, List<Field> inputs) {

  public static final TaskData NONE = new TaskData(List.of(), List.of());

  public TaskData {
    steps = List.copyOf(steps);
    inputs = List.copyOf(inputs);
  }

  public boolean isEmpty() {
    return steps.isEmpty() && inputs.isEmpty();
  }

  /** O que uma etapa ou uma exceção do nível deixou, pelo endereço dela. */
  public record Step(String step, String name, List<Field> fields) {

    public Step {
      Objects.requireNonNull(step, "step");
      Objects.requireNonNull(name, "name");
      fields = List.copyOf(fields);
    }
  }

  /**
   * Um dado, com o tipo do campo que o produziu ({@link StepField#TYPES}).
   *
   * <p>
   * NOTE: {@code itemType} é o tipo dos itens da lista, e {@code null} nos
   * demais; {@code fields} são os subcampos do grupo, e é vazio nos demais.
   * {@code value} é {@link String}, {@link Double}, {@link Boolean} ou uma
   * {@link List}: a do campo de lista, as linhas do grupo, cada uma pelo id do
   * subcampo, ou os valores dos itens de um "para cada", com {@code null} na
   * posição do item sem valor. O arquivo é só o nome dele.
   */
  public record Field(String id, String label, String type, String itemType,
      List<Subfield> fields, Object value) {

    public Field {
      Objects.requireNonNull(id, "id");
      Objects.requireNonNull(label, "label");
      Objects.requireNonNull(type, "type");
      Objects.requireNonNull(value, "value");
      fields = List.copyOf(fields);
    }

    /** O dado que não é lista nem grupo. */
    static Field plain(String id, String label, String type, Object value) {
      return new Field(id, label, type, null, List.of(), value);
    }
  }

  /** Um subcampo do grupo, na ordem do desenho. */
  public record Subfield(String id, String label, String type) {

    public Subfield {
      Objects.requireNonNull(id, "id");
      Objects.requireNonNull(label, "label");
      Objects.requireNonNull(type, "type");
    }
  }
}
