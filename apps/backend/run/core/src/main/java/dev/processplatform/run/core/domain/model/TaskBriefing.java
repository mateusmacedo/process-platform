package dev.processplatform.run.core.domain.model;

import java.util.Objects;
import java.util.Optional;

import dev.processplatform.process.graph.domain.model.TaskData;

/**
 * O que a pessoa lê na tarefa humana e na aprovação além do formulário: o
 * assunto, a prioridade, as instruções e o resultado esperado do desenho, e os
 * dados do processo no escopo da etapa quando a tarefa abriu.
 *
 * <p>
 * NOTE: o que o desenho não define, ou a execução não calculou, falta aqui, e
 * o {@code task} aplica o padrão dele. {@code omittedFields} conta os campos
 * que ficaram de fora porque os dados passaram do teto.
 */
public record TaskBriefing(Optional<String> subject,
    Optional<Integer> priority, Optional<String> instructions,
    Optional<String> expectedResult, TaskData data, int omittedFields) {

  /** A tarefa sem nada a ler além do formulário. */
  public static final TaskBriefing NONE = new TaskBriefing(Optional.empty(),
      Optional.empty(), Optional.empty(), Optional.empty(), TaskData.NONE, 0);

  public TaskBriefing {
    subject = Texts.optional(subject);
    Objects.requireNonNull(priority, "priority");
    instructions = Texts.optional(instructions);
    expectedResult = Texts.optional(expectedResult);
    Objects.requireNonNull(data, "data");
    if (omittedFields < 0) {
      throw new IllegalArgumentException(
          "a contagem dos campos cortados não pode ser negativa: "
              + omittedFields);
    }
  }

  /** WHY: com tudo cortado pelo teto, a pessoa ainda precisa saber disso. */
  public boolean hasData() {
    return !data.isEmpty() || omittedFields > 0;
  }
}
