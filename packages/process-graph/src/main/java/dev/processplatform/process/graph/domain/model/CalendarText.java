package dev.processplatform.process.graph.domain.model;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.Month;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Datas e horários escritos como o editor os grava: horário {@code HH:MM},
 * data {@code AAAA-MM-DD}, data e horário locais {@code AAAA-MM-DDTHH:MM},
 * sem fuso, e o instante do temporizador, a data e o horário com o
 * deslocamento do fuso do navegador ({@code AAAA-MM-DDTHH:MM±HH:MM},
 * ADR 0043).
 */
public final class CalendarText {

  private static final Pattern TIME = Pattern
      .compile("^([01]\\d|2[0-3]):[0-5]\\d$");
  private static final Pattern DATE = Pattern
      .compile("^(\\d{4})-(\\d{2})-(\\d{2})$");
  private static final Pattern OFFSET = Pattern
      .compile("^([+-])(\\d{2}):([0-5]\\d)$");
  private static final String DATE_TIME_SEPARATOR = "T";
  private static final int LOCAL_DATE_TIME_LENGTH = "AAAA-MM-DDTHH:MM"
      .length();
  private static final int MINUTES_PER_HOUR = 60;
  private static final int SECONDS_PER_MINUTE = 60;
  private static final int LARGEST_OFFSET_MINUTES = 18 * MINUTES_PER_HOUR;

  /**
   * WHY: o editor confere a data com o {@code Date.UTC} do JavaScript, que
   * soma 1900 aos anos de 0 a 99; esses anos nunca passam lá, e não podem
   * passar aqui.
   */
  private static final int FIRST_YEAR_THE_EDITOR_ACCEPTS = 100;

  private CalendarText() {
  }

  public static boolean isTime(String value) {
    return value != null && TIME.matcher(value).matches();
  }

  /** Data de calendário real: recusa 31/02 e afins. */
  public static boolean isDate(String value) {
    if (value == null) {
      return false;
    }
    Matcher match = DATE.matcher(value);
    if (!match.matches()) {
      return false;
    }
    int year = Integer.parseInt(match.group(1));
    int month = Integer.parseInt(match.group(2));
    int day = Integer.parseInt(match.group(3));
    return year >= FIRST_YEAR_THE_EDITOR_ACCEPTS && isRealDate(year, month,
        day);
  }

  public static boolean isDateTime(String value) {
    if (value == null) {
      return false;
    }
    String[] parts = value.split(DATE_TIME_SEPARATOR, -1);
    String time = parts.length > 1 ? parts[1] : null;
    return isDate(parts[0]) && isTime(time);
  }

  /** A data e o horário com o deslocamento do fuso: {@code ...T10:00-03:00}. */
  public static boolean hasOffset(String value) {
    if (value == null || value.length() <= LOCAL_DATE_TIME_LENGTH) {
      return false;
    }
    return isDateTime(value.substring(0, LOCAL_DATE_TIME_LENGTH))
        && offsetMinutes(value.substring(LOCAL_DATE_TIME_LENGTH)) != null;
  }

  /** O instante do temporizador, com ou sem o deslocamento do fuso. */
  public static boolean isMoment(String value) {
    return isDateTime(value) || hasOffset(value);
  }

  /**
   * O instante que o texto marca, ou {@code null} quando ele não é um: com o
   * deslocamento, o instante exato; sem ele, a data e o horário lidos em UTC.
   */
  public static Instant momentOf(String value) {
    if (isDateTime(value)) {
      return localPart(value).toInstant(ZoneOffset.UTC);
    }
    if (!hasOffset(value)) {
      return null;
    }
    int minutes = offsetMinutes(value.substring(LOCAL_DATE_TIME_LENGTH));
    return localPart(value)
        .toInstant(ZoneOffset.ofTotalSeconds(minutes * SECONDS_PER_MINUTE));
  }

  /**
   * WHY: como o editor, a data e o horário são o que vem antes e depois do
   * primeiro {@code T}; o que vem depois do horário não conta.
   */
  private static LocalDateTime localPart(String value) {
    return LocalDateTime.parse(value.substring(0, LOCAL_DATE_TIME_LENGTH));
  }

  /**
   * Os minutos do deslocamento {@code ±HH:MM}, com o sinal, ou {@code null}
   * fora da forma ou além das 18 horas que um fuso alcança.
   */
  private static Integer offsetMinutes(String text) {
    Matcher match = OFFSET.matcher(text);
    if (!match.matches()) {
      return null;
    }
    int minutes = Integer.parseInt(match.group(2)) * MINUTES_PER_HOUR
        + Integer.parseInt(match.group(3));
    if (minutes > LARGEST_OFFSET_MINUTES) {
      return null;
    }
    return "-".equals(match.group(1)) ? -minutes : minutes;
  }

  /** Dia que existe no calendário: recusa 31/02 e o mês 13. */
  static boolean isRealDate(int year, int month, int day) {
    return isMonth(month) && YearMonth.of(year, month).isValidDay(day);
  }

  private static boolean isMonth(int month) {
    return month >= Month.JANUARY.getValue()
        && month <= Month.DECEMBER.getValue();
  }
}
