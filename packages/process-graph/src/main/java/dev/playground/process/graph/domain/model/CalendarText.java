package dev.playground.process.graph.domain.model;

import java.time.Month;
import java.time.YearMonth;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Datas e horários escritos como o editor os grava: horário {@code HH:MM},
 * data {@code AAAA-MM-DD} e data e horário locais {@code AAAA-MM-DDTHH:MM},
 * sem fuso.
 */
public final class CalendarText {

  private static final Pattern TIME = Pattern
      .compile("^([01]\\d|2[0-3]):[0-5]\\d$");
  private static final Pattern DATE = Pattern
      .compile("^(\\d{4})-(\\d{2})-(\\d{2})$");
  private static final String DATE_TIME_SEPARATOR = "T";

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

  /** Dia que existe no calendário: recusa 31/02 e o mês 13. */
  static boolean isRealDate(int year, int month, int day) {
    return isMonth(month) && YearMonth.of(year, month).isValidDay(day);
  }

  private static boolean isMonth(int month) {
    return month >= Month.JANUARY.getValue()
        && month <= Month.DECEMBER.getValue();
  }
}
