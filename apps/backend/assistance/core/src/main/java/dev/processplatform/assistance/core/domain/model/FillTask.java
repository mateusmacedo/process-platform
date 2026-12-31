package dev.processplatform.assistance.core.domain.model;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import dev.processplatform.assistance.core.AssistanceError;

/**
 * A tarefa como o {@code task} a mostra a quem pede, só com o que o
 * preenchimento usa. Arquivo, referência de arquivo, candidato e valor digitado
 * no formulário ficam de fora.
 *
 * @param eligible
 *          se a pessoa do pedido pode responder hoje
 * @param claimedBy
 *          quem assumiu
 * @param processData
 *          as entradas e os dados das etapas anteriores
 * @param omittedFields
 *          quantos dados o {@code task} deixou de mandar
 */
public record FillTask(String taskId, String cardId, String stepName,
    String state, boolean eligible, Optional<String> claimedBy,
    Optional<Instant> dueAt, Optional<String> instructions,
    Optional<String> expectedResult, Optional<String> description,
    List<Field> fields, List<LabelledValue> processData, int omittedFields) {

  /** Um campo do formulário da tarefa. */
  public record Field(String fieldId, String type, String label) {

    public Field {
      Objects.requireNonNull(fieldId, "fieldId");
      Objects.requireNonNull(type, "type");
      Objects.requireNonNull(label, "label");
    }

    boolean isText() {
      return "text".equals(type) || "long-text".equals(type);
    }
  }

  /**
   * O campo pedido, se a pessoa pode responder a tarefa agora e ele é de texto.
   * A leitura de quem pede não basta: a posse e o prazo mudam o que ela pode.
   */
  public Field requireFillable(PersonId person, String fieldId, Instant now) {
    requireAnswerableBy(person, now);
    return fields.stream()
        .filter(field -> field.fieldId().equals(fieldId) && field.isText())
        .findFirst()
        .orElseThrow(() -> AssistanceError.invalidField("target.fieldId",
            "Só dá para ajudar com um campo de texto desta tarefa."));
  }

  private void requireAnswerableBy(PersonId person, Instant now) {
    boolean claimedByAnother = claimedBy
        .filter(owner -> !owner.equals(person.value())).isPresent();
    boolean overdue = dueAt.filter(due -> !now.isBefore(due)).isPresent();
    if (!"open".equals(state) || !eligible || claimedByAnother || overdue) {
      throw AssistanceError.invalidField("target.taskId",
          "Você não pode responder esta tarefa agora.");
    }
  }

  public FillTask {
    Objects.requireNonNull(taskId, "taskId");
    Objects.requireNonNull(cardId, "cardId");
    Objects.requireNonNull(stepName, "stepName");
    Objects.requireNonNull(state, "state");
    Objects.requireNonNull(claimedBy, "claimedBy");
    Objects.requireNonNull(dueAt, "dueAt");
    Objects.requireNonNull(instructions, "instructions");
    Objects.requireNonNull(expectedResult, "expectedResult");
    Objects.requireNonNull(description, "description");
    fields = List.copyOf(fields);
    processData = List.copyOf(processData);
  }
}
