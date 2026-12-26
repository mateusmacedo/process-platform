package dev.processplatform.process.graph.domain.model;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Optional;

import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;

/**
 * Quando um Início por tempo ocorre (BPMN 10.4.2): a data ou o ciclo
 * ({@link TimerCycle}), um dos dois, já calculado e em ISO 8601, lido no fuso
 * {@code timeZone} da base IANA, ou em UTC sem ele. A duração não serve: nada
 * diz de onde contá-la antes de o processo começar.
 *
 * <p>
 * WHY: não há relógio nem agenda aqui. Quem agenda guarda este registro, o
 * instante da ativação e quantas ocorrências já houve, e pergunta a seguinte.
 * Enquanto a parada durou, as que venceram continuam na fila, em ordem.
 */
public record StartSchedule(String timeDate, String timeCycle,
    String timeZone) {

  /** O agendamento lido, ou o motivo de não haver um. */
  public record Reading(StartSchedule schedule, String problem) {
  }

  private static final String UNKNOWN_ZONE = "O fuso horário do Início não "
      + "existe na base IANA.";

  public StartSchedule {
    if (!isTimeZone(timeZone)) {
      throw new IllegalArgumentException(UNKNOWN_ZONE);
    }
    boolean byDate = timeCycle == null && IsoTime.isMoment(timeDate);
    boolean byCycle = timeDate == null && TimerCycle.isCycle(timeCycle);
    if (!byDate && !byCycle) {
      throw new IllegalArgumentException("o Início por tempo leva a data ou a "
          + "repetição em ISO 8601, uma das duas");
    }
  }

  /** O nome é de um fuso da base IANA, ou falta, que é UTC. */
  public static boolean isTimeZone(String name) {
    return name == null || ZoneId.getAvailableZoneIds().contains(name);
  }

  /**
   * O agendamento da definição do Início, com a expressão calculada. Quem o usa
   * calcula uma vez, na ativação, e guarda o resultado.
   */
  public static Reading of(EventDefinition.TimerDefinition timer,
      ExpressionEngine expressions) {
    String zone = RunStep.filled(timer.timeZone());
    if (!isTimeZone(zone)) {
      return new Reading(null, UNKNOWN_ZONE);
    }
    RunTimers.Reading read = RunTimers.read(expressions,
        BoundaryClock.of(timer));
    RunTimer time = read.timer();
    return time == null
        ? new Reading(null, read.problem())
        : new Reading(
            new StartSchedule(time.timeDate(), time.timeCycle(), zone), null);
  }

  /**
   * O instante da ocorrência seguinte às {@code previous} que já houve desde
   * {@code activatedAt}, ou vazio quando não há outra.
   *
   * <p>
   * NOTE: a data ocorre uma vez, e a que já passou ocorre logo. O ciclo que
   * ficou inteiro antes da ativação não ocorre.
   */
  public Optional<Instant> next(Instant activatedAt, int previous) {
    if (timeCycle != null) {
      return TimerCycle.of(timeCycle, zone()).next(activatedAt, previous);
    }
    return previous > 0
        ? Optional.empty()
        : Optional.of(IsoTime.momentOf(timeDate, zone()));
  }

  private ZoneId zone() {
    return timeZone == null ? ZoneOffset.UTC : ZoneId.of(timeZone);
  }
}
