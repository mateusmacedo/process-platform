package dev.processplatform.task.core.domain.model;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Os dados do processo que a etapa tinha à vista quando a tarefa abriu, só
 * para a pessoa ler: as entradas do subprocesso em que a etapa está e o que
 * cada etapa anterior deixou, na ordem em que deixou. {@code omittedFields}
 * conta os campos que a execução tirou porque os dados passaram do teto dela.
 *
 * <p>
 * NOTE: é um retrato da abertura e não muda mais. O núcleo não decide nada por
 * ele: o tipo e o valor de cada campo ficam como a execução os mandou, sem
 * conferência, para um dado fora do esperado não impedir a tarefa de abrir.
 */
public record ProcessData(List<Field> inputs, List<Step> steps,
    int omittedFields) {

  /** A tarefa sem dado do processo para mostrar. */
  public static final ProcessData NONE = new ProcessData(List.of(), List.of(),
      0);

  public ProcessData {
    inputs = List.copyOf(inputs);
    steps = List.copyOf(steps);
    if (omittedFields < 0) {
      throw new IllegalArgumentException(
          "a contagem dos campos cortados não é negativa: " + omittedFields);
    }
  }

  /** Diz se não há nada a mostrar, nem um campo cortado a contar. */
  public boolean isEmpty() {
    return inputs.isEmpty() && steps.isEmpty() && omittedFields == 0;
  }

  /** O que uma etapa deixou, com o endereço e o nome dela. */
  public record Step(String step, String name, List<Field> fields) {

    public Step {
      Objects.requireNonNull(step, "step");
      Objects.requireNonNull(name, "name");
      fields = List.copyOf(fields);
    }
  }

  /**
   * Um dado com o rótulo e o tipo; {@code itemType} só existe na lista e
   * {@code fields}, os subcampos, só no grupo.
   *
   * <p>
   * NOTE: {@code value} é texto, número, marca ou lista: a dos itens, a das
   * linhas do grupo (cada uma pelo id do subcampo) ou, no resultado de um
   * "para cada", a dos valores dos itens, com {@code null} no item sem valor.
   */
  public record Field(String id, String label, String type,
      Optional<String> itemType, List<Subfield> fields, Object value) {

    public Field {
      Objects.requireNonNull(id, "id");
      Objects.requireNonNull(label, "label");
      Objects.requireNonNull(type, "type");
      Objects.requireNonNull(itemType, "itemType");
      fields = List.copyOf(fields);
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
