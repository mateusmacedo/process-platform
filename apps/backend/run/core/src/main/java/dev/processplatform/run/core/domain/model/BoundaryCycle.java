package dev.processplatform.run.core.domain.model;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.function.IntPredicate;

import dev.processplatform.process.graph.domain.model.RunTimer;
import dev.processplatform.process.graph.domain.model.TimerCycle;

/**
 * O ciclo do relógio de uma borda: o texto dele em ISO 8601, com a expressão já
 * calculada, o número da ocorrência que o relógio espera, a partir de 1, e o
 * instante em que a contagem começou.
 *
 * <p>
 * WHY: os três bastam para refazer o relógio em outra execução
 * ({@link #timer}), que é o que a migração leva.
 */
public record BoundaryCycle(String timeCycle, int occurrence,
    Instant startedAt) {

  private static final int FARTHEST = 1 << 30;
  private static final String SEPARATOR = "/";
  private static final int WITH_BOTH_SIDES = 3;
  private static final String DURATION = "P";

  public BoundaryCycle {
    if (!TimerCycle.isCycle(timeCycle)) {
      throw new IllegalArgumentException("o ciclo da borda não é ISO 8601");
    }
    if (occurrence < 1) {
      throw new IllegalArgumentException("a ocorrência conta a partir de 1");
    }
    Objects.requireNonNull(startedAt, "startedAt");
  }

  /**
   * O ciclo de um relógio armado no instante dado; vazio no que não se repete.
   *
   * <p>
   * NOTE: o relógio recém-armado ainda não tem o começo da contagem, que é o
   * instante em que ele armou ({@link RunTimer#startedAt}).
   */
  public static Optional<BoundaryCycle> of(RunTimer timer, Instant armedAt) {
    if (timer.timeCycle() == null) {
      return Optional.empty();
    }
    Instant start = timer.startedAt() == null ? armedAt : timer.startedAt();
    return Optional.of(
        new BoundaryCycle(timer.timeCycle(), timer.occurrence(), start));
  }

  /** O relógio do ciclo, na ocorrência em que ele está. */
  public RunTimer timer() {
    return new RunTimer(null, null, timeCycle, occurrence, startedAt);
  }

  /**
   * Quantas ocorrências o ciclo tem, contadas do começo; vazio quando ele não
   * acaba.
   *
   * <p>
   * NOTE: o ciclo que ficou inteiro no passado tem uma, porque dispara no próprio
   * começo ({@link RunTimer#dueAt}).
   */
  public Optional<Integer> occurrences() {
    TimerCycle cycle = TimerCycle.of(timeCycle);
    if (!ends(cycle)) {
      return Optional.empty();
    }
    int total = lastThat(
        number -> cycle.next(startedAt, number - 1).isPresent());
    return Optional.of(Math.max(1, total));
  }

  /**
   * Quantas ocorrências, a partir da que o relógio espera, já passaram do
   * instante dado: as que o worker parado deixou para trás.
   */
  public int overdue(Instant now) {
    TimerCycle cycle = TimerCycle.of(timeCycle);
    int previous = occurrence - 1;
    return lastThat(number -> cycle.next(startedAt, previous + number - 1)
        .filter(due -> due.isBefore(now)).isPresent());
  }

  /** O ciclo acaba pelo número de repetições ou pela data do fim escrita. */
  private boolean ends(TimerCycle cycle) {
    String[] parts = timeCycle.split(SEPARATOR);
    boolean endsOnDate = parts.length == WITH_BOTH_SIDES
        && parts[1].startsWith(DURATION);
    return endsOnDate || !cycle.allows(FARTHEST);
  }

  /**
   * O maior número, a partir de 1, que ainda atende à condição, que vale até um
   * ponto e depois não vale mais; 0 quando nem o primeiro atende.
   *
   * <p>
   * WHY: o ciclo pode ter centenas de milhares de ocorrências, e contar uma a
   * uma passaria do tempo que o motor dá a um passo do workflow.
   */
  private static int lastThat(IntPredicate holds) {
    int known = 0;
    int beyond = 1;
    while (beyond < FARTHEST && holds.test(beyond)) {
      known = beyond;
      beyond *= 2;
    }
    while (beyond - known > 1) {
      int middle = known + (beyond - known) / 2;
      if (holds.test(middle)) {
        known = middle;
      } else {
        beyond = middle;
      }
    }
    return known;
  }
}
