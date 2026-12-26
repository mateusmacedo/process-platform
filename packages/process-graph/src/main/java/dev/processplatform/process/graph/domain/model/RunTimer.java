package dev.processplatform.process.graph.domain.model;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

/**
 * O tempo de um relógio já armado, em ISO 8601 ({@link IsoTime}) e com a
 * expressão já calculada: a data em que vence, a duração até vencer ou o ciclo
 * ({@link TimerCycle}), um dos três. No ciclo, {@code occurrence} é o número da
 * ocorrência que o relógio espera, a partir de 1.
 *
 * <p>
 * WHY: o interpretador não tem relógio. Ele diz o tempo, e quem executa a
 * versão o transforma em instante ({@link #dueAt}). {@code startedAt} é o
 * instante em que a contagem começou, que quem executa grava no estado
 * ({@link RunState#clocksStartedAt}); com ele, o vencimento sai só do estado,
 * também depois do recomeço do histórico, e o atraso de uma ocorrência não
 * passa para a seguinte. Ele falta ({@code null}) no relógio recém-armado, no
 * da simulação e no gravado antes dele.
 */
public record RunTimer(String timeDate, String timeDuration, String timeCycle,
    Integer occurrence, Instant startedAt) {

  public RunTimer {
    boolean byDate = timeDuration == null && timeCycle == null
        && IsoTime.isMoment(timeDate);
    boolean byDuration = timeDate == null && timeCycle == null
        && IsoTime.isDuration(timeDuration);
    boolean byCycle = timeDate == null && timeDuration == null
        && TimerCycle.isCycle(timeCycle);
    if (!byDate && !byDuration && !byCycle) {
      throw new IllegalArgumentException("o relógio leva a data, a duração ou "
          + "a repetição em ISO 8601, uma das três");
    }
    boolean numbered = occurrence != null && occurrence >= 1;
    if (byCycle ? !numbered : occurrence != null) {
      throw new IllegalArgumentException(
          "a repetição, e só ela, leva o número da ocorrência, a partir de 1");
    }
  }

  /** O relógio que não se repete, ainda sem o começo da contagem. */
  public RunTimer(String timeDate, String timeDuration) {
    this(timeDate, timeDuration, null, null, null);
  }

  /** O relógio que vence no instante dado. */
  public static RunTimer at(Instant due) {
    return new RunTimer(Objects.requireNonNull(due, "due").toString(), null);
  }

  /** O relógio da primeira ocorrência do ciclo. */
  public static RunTimer every(String timeCycle) {
    return new RunTimer(null, null, timeCycle, 1, null);
  }

  /**
   * O instante do vencimento: conta do começo da contagem e, enquanto ele
   * falta, de {@code armedAt}.
   *
   * <p>
   * NOTE: o ciclo que ficou inteiro no passado vence no próprio começo, como a
   * data que já passou.
   */
  public Instant dueAt(Instant armedAt) {
    Instant start = startedAt == null ? armedAt : startedAt;
    if (timeDate != null) {
      return IsoTime.momentOf(timeDate);
    }
    if (timeDuration != null) {
      return IsoTime.after(start, timeDuration);
    }
    int previous = startedAt == null ? 0 : occurrence - 1;
    return TimerCycle.of(timeCycle).next(start, previous).orElse(start);
  }

  /** O mesmo relógio com o começo da contagem, que não muda depois de dito. */
  RunTimer startedFrom(Instant start) {
    return startedAt == null
        ? new RunTimer(timeDate, timeDuration, timeCycle, occurrence, start)
        : this;
  }

  /**
   * O relógio da ocorrência seguinte, enquanto o ciclo não acaba. Sem o começo
   * da contagem, só o número de repetições o encerra.
   */
  Optional<RunTimer> following() {
    if (timeCycle == null) {
      return Optional.empty();
    }
    TimerCycle cycle = TimerCycle.of(timeCycle);
    boolean goesOn = startedAt == null
        ? cycle.allows(occurrence + 1)
        : cycle.next(startedAt, occurrence).isPresent();
    return goesOn
        ? Optional.of(
            new RunTimer(null, null, timeCycle, occurrence + 1, startedAt))
        : Optional.empty();
  }
}
