package dev.processplatform.process.graph.domain.model;

import java.time.Instant;
import java.util.Objects;

/**
 * O tempo de um relógio já armado, em ISO 8601 ({@link IsoTime}) e com a
 * expressão já calculada: a data em que vence ou a duração até vencer, uma das
 * duas.
 *
 * <p>
 * WHY: o interpretador não tem relógio. Ele diz o tempo, e quem executa a
 * versão soma a duração ao instante em que armou ({@link #dueAt}).
 */
public record RunTimer(String timeDate, String timeDuration) {

  public RunTimer {
    boolean byDate = timeDuration == null && IsoTime.isMoment(timeDate);
    boolean byDuration = timeDate == null && IsoTime.isDuration(timeDuration);
    if (!byDate && !byDuration) {
      throw new IllegalArgumentException(
          "o relógio leva a data ou a duração em ISO 8601, uma das duas");
    }
  }

  /** O relógio que vence no instante dado. */
  public static RunTimer at(Instant due) {
    return new RunTimer(Objects.requireNonNull(due, "due").toString(), null);
  }

  /** O instante do vencimento de um relógio armado em {@code armedAt}. */
  public Instant dueAt(Instant armedAt) {
    return timeDate == null
        ? IsoTime.after(armedAt, timeDuration)
        : IsoTime.momentOf(timeDate);
  }
}
