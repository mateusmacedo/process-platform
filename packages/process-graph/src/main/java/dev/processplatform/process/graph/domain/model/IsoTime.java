package dev.processplatform.process.graph.domain.model;

import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.Period;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.time.format.ResolverStyle;
import java.time.temporal.TemporalAccessor;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * As datas e as durações em ISO 8601 do {@code TimerEventDefinition} do BPMN: a
 * data com o horário ({@code 2026-12-25T10:00}, com os segundos e o
 * deslocamento do fuso opcionais) e a duração ({@code P1M2DT3H}).
 *
 * <p>
 * NOTE: sem o deslocamento, a data é lida em UTC, como em {@link CalendarText},
 * e os meses e os anos da duração são os do calendário em UTC. A data sem
 * horário fica de fora, porque não marca um instante; a duração não tem sinal,
 * e a fração só vale nos segundos.
 */
public final class IsoTime {

  private static final DateTimeFormatter MOMENT = new DateTimeFormatterBuilder()
      .append(DateTimeFormatter.ISO_LOCAL_DATE_TIME).optionalStart()
      .appendOffsetId().optionalEnd().toFormatter(Locale.ROOT)
      .withResolverStyle(ResolverStyle.STRICT);
  private static final Pattern DURATION = Pattern
      .compile("P([\\dYMWD]*)(T[\\dHMS.]+)?");

  /**
   * WHY: o {@link Period} estoura a conta com um número grande demais, e
   * nenhum prazo de processo precisa de sete algarismos numa unidade.
   */
  private static final Pattern LONG_NUMBER = Pattern.compile("\\d{7}");

  private IsoTime() {
  }

  /** A duração separada na parte do calendário e na do relógio. */
  record Span(Period calendar, java.time.Duration clock) {
  }

  public static boolean isMoment(String text) {
    return momentOf(text) != null;
  }

  public static boolean isDuration(String text) {
    return spanOf(text) != null;
  }

  /** O instante que a data marca, ou {@code null} quando ela não é uma. */
  public static Instant momentOf(String text) {
    return momentOf(text, ZoneOffset.UTC);
  }

  /** O mesmo instante, com a data sem deslocamento lida no fuso dado. */
  static Instant momentOf(String text, ZoneId zone) {
    if (text == null) {
      return null;
    }
    try {
      TemporalAccessor read = MOMENT.parseBest(text, OffsetDateTime::from,
          LocalDateTime::from);
      return read instanceof OffsetDateTime exact
          ? exact.toInstant()
          : LocalDateTime.from(read).atZone(zone).toInstant();
    } catch (DateTimeException outOfForm) {
      return null;
    }
  }

  /** O fim da duração contada de {@code start}, ou {@code null} sem uma. */
  public static Instant after(Instant start, String duration) {
    Span span = spanOf(duration);
    return span == null
        ? null
        : start.atOffset(ZoneOffset.UTC).plus(span.calendar())
            .plus(span.clock()).toInstant();
  }

  static Span spanOf(String text) {
    if (text == null || LONG_NUMBER.matcher(text).find()) {
      return null;
    }
    Matcher match = DURATION.matcher(text);
    if (!match.matches()) {
      return null;
    }
    String calendar = match.group(1);
    String clock = match.group(2);
    if (calendar.isEmpty() && clock == null) {
      return null;
    }
    try {
      return new Span(
          calendar.isEmpty() ? Period.ZERO : Period.parse("P" + calendar),
          clock == null
              ? java.time.Duration.ZERO
              : java.time.Duration.parse("P" + clock));
    } catch (DateTimeException outOfForm) {
      return null;
    }
  }
}
