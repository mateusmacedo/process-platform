package dev.processplatform.process.graph.domain.model;

import java.util.Objects;
import java.util.Optional;

/**
 * A repetição da tarefa humana ou da aprovação, como o documento grava:
 * {@code {"mode":"parallel","source":{"kind":"count","expression":"3"}}}, com
 * {@code maxConcurrency} e {@code completionCondition} opcionais.
 *
 * <p>
 * NOTE: o valor guarda o que o documento traz, mesmo fora da regra; quem diz
 * se ele serve é {@link #isValid()}, e a validação do grafo aponta o que não
 * serve.
 */
public record Repetition(String mode, Double maxConcurrency, Source source,
    String completionCondition) {

  /** De onde vêm as instâncias; {@code expression} pode faltar. */
  public record Source(String kind, String expression) {

    public Source {
      Objects.requireNonNull(kind, "kind");
    }
  }

  public Repetition {
    Objects.requireNonNull(mode, "mode");
    Objects.requireNonNull(source, "source");
  }

  /** O modo, a origem e o teto conhecidos, com a expressão que eles pedem. */
  public boolean isValid() {
    return interpreted() != null;
  }

  /** A repetição já interpretada, ou {@code null} quando o valor não serve. */
  public StepRepetition interpreted() {
    Optional<StepRepetition.Mode> knownMode = StepRepetition.Mode
        .fromValue(mode);
    Optional<StepRepetition.Origin> knownOrigin = StepRepetition.Origin
        .fromValue(source.kind());
    if (knownMode.isEmpty() || knownOrigin.isEmpty()
        || !hasValidConcurrency()) {
      return null;
    }
    StepRepetition.Origin origin = knownOrigin.get();
    if (origin.needsExpression() && !hasSourceExpression()) {
      return null;
    }
    return new StepRepetition(knownMode.get(), concurrency(knownMode.get()),
        origin,
        origin.needsExpression() ? Names.trim(source.expression()) : null,
        hasCompletionCondition() ? Names.trim(completionCondition) : null);
  }

  /** O teto de instâncias abertas é opcional; escrito, é inteiro e cabe. */
  public boolean hasValidConcurrency() {
    return maxConcurrency == null || ConcurrentItems.isValid(maxConcurrency);
  }

  public boolean hasSourceExpression() {
    return !Names.isBlank(source.expression());
  }

  public boolean hasCompletionCondition() {
    return !Names.isBlank(completionCondition);
  }

  private int concurrency(StepRepetition.Mode known) {
    if (known == StepRepetition.Mode.SEQUENTIAL) {
      return 1;
    }
    return maxConcurrency == null
        ? StepRepetition.MAX_INSTANCES
        : maxConcurrency.intValue();
  }
}
