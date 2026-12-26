package dev.processplatform.process.graph.domain.model;

import java.time.DateTimeException;
import java.time.Instant;
import java.time.Period;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * O ciclo do ISO 8601 ({@code timeCycle} do {@code TimerEventDefinition} do
 * BPMN): {@code R/PT1H}, {@code R5/P1D}, com o início
 * ({@code R/2026-01-05T09:00/P7D}), com o fim ({@code R3/P1D/2026-01-31T18:00})
 * ou com os dois, em que a distância entre eles é o intervalo.
 *
 * <p>
 * NOTE: o número depois do {@code R} é o total de ocorrências, e sem ele o
 * ciclo não acaba. Sem início nem fim, a primeira ocorrência é um intervalo
 * depois do começo da contagem; com início, a primeira é o próprio início; com
 * fim, a última é o próprio fim.
 *
 * <p>
 * WHY: não há relógio aqui. Quem usa diz o começo da contagem e quantas
 * ocorrências já houve, e cada uma sai sempre do mesmo ponto de partida, e não
 * da anterior: o atraso de um disparo não passa para o seguinte, e o ciclo
 * mensal que começa no dia 31 volta ao dia 31 depois de fevereiro.
 */
public final class TimerCycle {

  /** O que impede o texto de ser um ciclo. */
  public enum Problem {
    OUT_OF_FORM,
    NO_REPETITION,
    TOO_SHORT
  }

  /** O menor intervalo entre duas ocorrências. */
  public static final java.time.Duration SHORTEST_INTERVAL = java.time.Duration
      .ofMinutes(1);

  private static final Pattern FORM = Pattern
      .compile("R(\\d{0,6})/([^/]+)(?:/([^/]+))?");

  private final Instant anchor;
  private final IsoTime.Span interval;
  private final long first;
  private final long last;
  private final Integer repetitions;
  private final ZoneId zone;

  private TimerCycle(Written written, ZoneId zone) {
    this.anchor = written.anchor();
    this.interval = written.interval();
    this.repetitions = written.repetitions();
    this.zone = zone;
    long total = repetitions == null ? Long.MAX_VALUE : repetitions;
    this.first = switch (written.anchoredAt()) {
      case COUNTING -> 1;
      case START -> 0;
      case END -> repetitions == null ? Long.MIN_VALUE : 1 - total;
    };
    this.last = switch (written.anchoredAt()) {
      case COUNTING -> total;
      case START -> total - 1;
      case END -> 0;
    };
  }

  /** De onde as ocorrências são contadas. */
  private enum Anchor {
    COUNTING,
    START,
    END
  }

  private record Written(Integer repetitions, Instant anchor,
      Anchor anchoredAt, IsoTime.Span interval) {
  }

  public static boolean isCycle(String text) {
    return problemOf(text) == null;
  }

  /** O problema do texto, ou {@code null} quando ele é um ciclo. */
  public static Problem problemOf(String text) {
    return problemOf(read(text, ZoneOffset.UTC));
  }

  private static Problem problemOf(Written written) {
    if (written == null) {
      return Problem.OUT_OF_FORM;
    }
    if (written.repetitions() != null && written.repetitions() == 0) {
      return Problem.NO_REPETITION;
    }
    return lengthOf(written.interval()).compareTo(SHORTEST_INTERVAL) < 0
        ? Problem.TOO_SHORT
        : null;
  }

  /** O ciclo com a data sem deslocamento, os meses e os anos em UTC. */
  public static TimerCycle of(String text) {
    return of(text, ZoneOffset.UTC);
  }

  /** O ciclo no calendário do fuso dado. */
  public static TimerCycle of(String text, ZoneId zone) {
    Written written = read(text, Objects.requireNonNull(zone, "zone"));
    Problem problem = problemOf(written);
    if (problem != null) {
      throw new IllegalArgumentException(
          "a repetição não é um ciclo do ISO 8601: " + problem);
    }
    return new TimerCycle(written, zone);
  }

  /**
   * A ocorrência seguinte às {@code previous} que já houve desde
   * {@code startedAt}, ou vazio quando o ciclo acabou. As que o início escrito
   * no ciclo põe antes de {@code startedAt} não contam.
   */
  public Optional<Instant> next(Instant startedAt, int previous) {
    ZonedDateTime origin = (anchor == null ? startedAt : anchor).atZone(zone);
    try {
      long index = Math.max(first, firstFrom(origin, startedAt)) + previous;
      return index > last
          ? Optional.empty()
          : Optional.of(occurrence(origin, index));
    } catch (DateTimeException | ArithmeticException beyondCalendar) {
      return Optional.empty();
    }
  }

  /** O total de ocorrências escrito no ciclo, vazio na repetição sem número. */
  public Optional<Integer> total() {
    return Optional.ofNullable(repetitions);
  }

  /**
   * Quantas ocorrências o ciclo tem de {@code startedAt} em diante, vazio
   * quando ele não acaba.
   *
   * <p>
   * NOTE: o ciclo que ficou inteiro no passado tem uma, porque dispara no próprio
   * começo ({@link RunTimer#dueAt}).
   */
  public Optional<Integer> total(Instant startedAt) {
    if (isEndless()) {
      return Optional.empty();
    }
    ZonedDateTime origin = (anchor == null ? startedAt : anchor).atZone(zone);
    try {
      long index = Math.max(first, firstFrom(origin, startedAt));
      long counted = Math.max(1, last - index + 1);
      return Optional.of((int) Math.min(counted, Integer.MAX_VALUE));
    } catch (DateTimeException | ArithmeticException beyondCalendar) {
      return Optional.of(1);
    }
  }

  /** Sem número de repetições e sem o fim escrito, que é a ocorrência zero. */
  private boolean isEndless() {
    return repetitions == null && last != 0;
  }

  /**
   * O número da ocorrência cabe no total escrito no ciclo. É o que se sabe sem
   * o começo da contagem: o fim e o início escritos podem acabar com ele antes.
   */
  public boolean allows(int occurrence) {
    return repetitions == null || occurrence <= repetitions;
  }

  /**
   * A primeira ocorrência que não fica antes de {@code start}. A conta pelo
   * tamanho médio do mês acha a vizinhança, e os passos acertam a exata.
   */
  private long firstFrom(ZonedDateTime origin, Instant start) {
    long index = java.time.Duration.between(origin.toInstant(), start)
        .dividedBy(lengthOf(interval));
    while (!occurrence(origin, index - 1).isBefore(start)) {
      index--;
    }
    while (occurrence(origin, index).isBefore(start)) {
      index++;
    }
    return index;
  }

  private Instant occurrence(ZonedDateTime origin, long index) {
    Period calendar = interval.calendar();
    return origin
        .plusMonths(Math.multiplyExact(calendar.toTotalMonths(), index))
        .plusDays(Math.multiplyExact(calendar.getDays(), index))
        .plus(interval.clock().multipliedBy(index)).toInstant();
  }

  /** O tamanho do intervalo, com o mês e o ano pela média do calendário. */
  private static java.time.Duration lengthOf(IsoTime.Span interval) {
    return ChronoUnit.MONTHS.getDuration()
        .multipliedBy(interval.calendar().toTotalMonths())
        .plusDays(interval.calendar().getDays()).plus(interval.clock());
  }

  private static Written read(String text, ZoneId zone) {
    Matcher match = FORM.matcher(text == null ? "" : text);
    if (!match.matches()) {
      return null;
    }
    Integer repetitions = match.group(1).isEmpty()
        ? null
        : Integer.valueOf(match.group(1));
    return match.group(3) == null
        ? written(repetitions, null, Anchor.COUNTING,
            IsoTime.spanOf(match.group(2)))
        : bounded(repetitions, match.group(2), match.group(3), zone);
  }

  /** O ciclo com o início e a duração, a duração e o fim ou os dois lados. */
  private static Written bounded(Integer repetitions, String left,
      String right, ZoneId zone) {
    Instant start = IsoTime.momentOf(left, zone);
    Instant end = IsoTime.momentOf(right, zone);
    if (start == null) {
      return written(repetitions, end, Anchor.END, IsoTime.spanOf(left));
    }
    return written(repetitions, start, Anchor.START,
        end == null ? IsoTime.spanOf(right) : between(start, end));
  }

  private static Written written(Integer repetitions, Instant anchor,
      Anchor anchoredAt, IsoTime.Span interval) {
    boolean anchorMissing = anchor == null && anchoredAt != Anchor.COUNTING;
    return interval == null || anchorMissing
        ? null
        : new Written(repetitions, anchor, anchoredAt, interval);
  }

  /** O fim antes do início não forma um intervalo. */
  private static IsoTime.Span between(Instant start, Instant end) {
    return end.isBefore(start)
        ? null
        : new IsoTime.Span(Period.ZERO, java.time.Duration.between(start, end));
  }
}
