package dev.processplatform.task.core.domain.model;

import java.util.Optional;

/**
 * O que a pessoa lê na tarefa antes do formulário: o assunto que a execução
 * calculou na abertura e as instruções e o resultado esperado do desenho.
 *
 * <p>
 * NOTE: tudo é opcional, e o texto em branco vale como ausente. Sem assunto, a
 * tarefa se apresenta pelo nome da etapa ({@link HumanTask#subject()}).
 */
public record TaskPresentation(Optional<String> subject,
    Optional<String> instructions, Optional<String> expectedResult) {

  /** A tarefa que se apresenta só pelo nome da etapa. */
  public static final TaskPresentation NONE = new TaskPresentation(
      Optional.empty(), Optional.empty(), Optional.empty());

  public TaskPresentation {
    subject = Texts.optional(subject);
    instructions = Texts.optional(instructions);
    expectedResult = Texts.optional(expectedResult);
  }
}
