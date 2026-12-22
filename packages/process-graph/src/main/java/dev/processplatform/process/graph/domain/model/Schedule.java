package dev.processplatform.process.graph.domain.model;

/**
 * Quando o processo começa sozinho: a recorrência ({@code once},
 * {@code daily}, {@code weekly} ou {@code monthly}), o horário {@code HH:MM}
 * e o dado que cada recorrência pede.
 *
 * <p>
 * NOTE: cada componente pode faltar ({@code null}); {@code date} vale na
 * execução única, {@code weekday} (0 é domingo) na semanal, e
 * {@code monthDay} ou {@code lastDayOfMonth} na mensal. O valor guarda o que
 * o documento traz, e {@link #isValid()} diz se ele serve.
 */
public record Schedule(String recurrence, String time, String date,
    Double weekday, Double monthDay, boolean lastDayOfMonth) {

  /** Último dia que qualquer mês tem; depois dele, só "último dia". */
  public static final int LAST_COMMON_MONTH_DAY = 28;
  private static final int SATURDAY = 6;

  public boolean isValid() {
    if (!CalendarText.isTime(time) || recurrence == null) {
      return false;
    }
    return switch (recurrence) {
      case "once" -> CalendarText.isDate(date);
      case "daily" -> true;
      case "weekly" -> Numbers.isIntegerBetween(weekday, 0, SATURDAY);
      case "monthly" -> lastDayOfMonth || Numbers.isIntegerBetween(monthDay, 1,
          LAST_COMMON_MONTH_DAY);
      default -> false;
    };
  }
}
