package dev.processplatform.process.graph.domain.model;

import java.util.Objects;
import java.util.Optional;

/**
 * A repetição de uma etapa já interpretada: o modo, quantas instâncias ficam
 * abertas ao mesmo tempo, de onde elas vêm e a condição que encerra antes.
 *
 * <p>
 * NOTE: {@code expression} falta na origem dos candidatos, e
 * {@code completionCondition} quando a etapa espera todas as instâncias.
 */
public record StepRepetition(Mode mode, int concurrency, Origin origin,
    String expression, String completionCondition) {

  /**
   * WHY: as etapas abertas moram no item da execução, de até 400 KB, e cada
   * gravação é uma transação de até 100 ações (ADR 0041).
   */
  public static final int MAX_INSTANCES = ConcurrentItems.MAX;

  /** Uma instância de cada vez, ou várias ao mesmo tempo. */
  public enum Mode {
    SEQUENTIAL("sequential"),
    PARALLEL("parallel");

    private final String value;

    Mode(String value) {
      this.value = value;
    }

    public String value() {
      return value;
    }

    public static Optional<Mode> fromValue(String value) {
      for (Mode mode : values()) {
        if (mode.value.equals(value)) {
          return Optional.of(mode);
        }
      }
      return Optional.empty();
    }
  }

  /**
   * Uma instância por item da lista, tantas quantas o número diz, ou uma por
   * candidato da tarefa.
   */
  public enum Origin {
    LIST("list", true),
    COUNT("count", true),
    CANDIDATES("candidates", false);

    private final String value;
    private final boolean needsExpression;

    Origin(String value, boolean needsExpression) {
      this.value = value;
      this.needsExpression = needsExpression;
    }

    public String value() {
      return value;
    }

    public boolean needsExpression() {
      return needsExpression;
    }

    /** Por que o resultado da expressão não serve à origem, ou vazio. */
    public Optional<String> problemOf(Object value) {
      RunExpressions.Computed read = RunInstances.read(this, value);
      return read.ok() ? Optional.empty() : Optional.of(read.problem());
    }

    public static Optional<Origin> fromValue(String value) {
      for (Origin origin : values()) {
        if (origin.value.equals(value)) {
          return Optional.of(origin);
        }
      }
      return Optional.empty();
    }
  }

  public StepRepetition {
    Objects.requireNonNull(mode, "mode");
    Objects.requireNonNull(origin, "origin");
  }
}
