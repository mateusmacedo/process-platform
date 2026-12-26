package dev.processplatform.process.graph.domain.model;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Como a tarefa humana e a aprovação se apresentam à pessoa: o assunto e a
 * prioridade que as expressões do desenho deram, e as instruções e o resultado
 * esperado que ele traz escritos.
 *
 * <p>
 * NOTE: o que o desenho não define falta ({@code null}), e quem mostra a
 * tarefa usa o padrão dele: o nome da etapa no assunto e a prioridade do meio.
 * {@code problems} são as expressões que não deram um valor que serve; a tarefa
 * abre assim mesmo, com o padrão.
 */
public record TaskPresentation(String subject, Integer priority,
    String instructions, String expectedResult, List<Problem> problems) {

  /** Quantos caracteres do assunto a tarefa leva; o resto é cortado. */
  public static final int MAX_SUBJECT = 200;

  /** A prioridade mais alta e a mais baixa que uma tarefa tem. */
  public static final int HIGHEST_PRIORITY = 0;
  public static final int LOWEST_PRIORITY = 10;

  private static final String NOT_A_SUBJECT = "o resultado precisa ser um "
      + "texto preenchido";
  private static final String NOT_A_PRIORITY = "o resultado precisa ser um "
      + "número inteiro de " + HIGHEST_PRIORITY + " a " + LOWEST_PRIORITY;

  /** O campo cuja expressão não serviu e o motivo, sem o valor dela. */
  public record Problem(NodeField field, String reason) {

    public Problem {
      Objects.requireNonNull(field, "field");
      Objects.requireNonNull(reason, "reason");
    }
  }

  public TaskPresentation {
    problems = List.copyOf(problems);
  }

  /** Por que o resultado não serve de assunto; vazio quando ele serve. */
  public static Optional<String> subjectProblem(Object result) {
    boolean serves = result instanceof String text && !Names.isBlank(text);
    return serves ? Optional.empty() : Optional.of(NOT_A_SUBJECT);
  }

  /** Por que o resultado não serve de prioridade; vazio quando ele serve. */
  public static Optional<String> priorityProblem(Object result) {
    boolean serves = result instanceof Number number
        && Numbers.isIntegerBetween(number.doubleValue(), HIGHEST_PRIORITY,
            LOWEST_PRIORITY);
    return serves ? Optional.empty() : Optional.of(NOT_A_PRIORITY);
  }
}
