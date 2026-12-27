package dev.processplatform.run.core.domain.model;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import dev.processplatform.process.graph.domain.model.StartSchedule;

/**
 * O agendamento de um Início por tempo e o instante de onde as ocorrências
 * dele são contadas.
 *
 * <p>
 * NOTE: a contagem é de quem agenda, e cada método a recebe em {@code previous}.
 */
public record StartClock(StartSchedule schedule, Instant since) {

  /**
   * As ocorrências vencidas e ainda não disparadas: quantas são e o instante
   * das primeiras.
   */
  public record Overdue(int count, List<Instant> earliest) {

    public Overdue {
      earliest = List.copyOf(earliest);
    }
  }

  /** Quantos instantes a contagem das vencidas cita. */
  static final int LISTED = 5;

  public StartClock {
    Objects.requireNonNull(schedule, "schedule");
    Objects.requireNonNull(since, "since");
  }

  /** A data marcada já tinha passado no instante dado. */
  public boolean isPastDate(Instant at) {
    return schedule.timeDate() != null
        && next(0).filter(date -> date.isBefore(at)).isPresent();
  }

  /** O instante da ocorrência seguinte às que já houve, ou vazio no fim. */
  public Optional<Instant> next(int previous) {
    return schedule.next(since, previous);
  }

  /** O mesmo agendamento segue a contagem de {@code earlier}. */
  public StartClock continuing(StartClock earlier) {
    return schedule.equals(earlier.schedule) ? earlier : this;
  }

  /**
   * As vencidas até {@code now}, com {@code previous} já disparadas.
   *
   * <p>
   * WHY: os instantes só crescem, e a busca dobra o passo e depois o divide:
   * um ciclo de um minuto parado por meses não custa uma conta por ocorrência.
   */
  public Overdue overdueAt(Instant now, int previous) {
    if (!isDue(previous, now)) {
      return new Overdue(0, List.of());
    }
    int step = 1;
    while (isDue(previous + step, now)) {
      step *= 2;
    }
    int due = step / 2;
    int beyond = step;
    while (beyond - due > 1) {
      int middle = due + (beyond - due) / 2;
      if (isDue(previous + middle, now)) {
        due = middle;
      } else {
        beyond = middle;
      }
    }
    return new Overdue(due + 1, earliest(previous, due + 1));
  }

  private List<Instant> earliest(int previous, int count) {
    List<Instant> instants = new ArrayList<>();
    for (int index = 0; index < Math.min(count, LISTED); index++) {
      next(previous + index).ifPresent(instants::add);
    }
    return instants;
  }

  private boolean isDue(int previous, Instant now) {
    return next(previous).filter(at -> !at.isAfter(now)).isPresent();
  }
}
