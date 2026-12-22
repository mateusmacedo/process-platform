package dev.processplatform.board.core.domain.model;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Objects;
import java.util.regex.Pattern;

import dev.processplatform.board.core.BoardError;

/** O prazo do cartão: a data, sem hora, e se ele já foi cumprido. */
public record CardDue(LocalDate date, boolean done) {

  private static final Pattern DATE_ONLY = Pattern
      .compile("\\d{4}-\\d{2}-\\d{2}");

  public CardDue {
    Objects.requireNonNull(date, "date");
  }

  /**
   * A data {@code AAAA-MM-DD} que existe no calendário, como o painel confere;
   * a outra é entrada inválida.
   */
  public static LocalDate dateOf(String text) {
    if (text == null || !DATE_ONLY.matcher(text).matches()) {
      throw invalidDate();
    }
    try {
      return LocalDate.parse(text);
    } catch (DateTimeParseException outsideTheCalendar) {
      throw invalidDate();
    }
  }

  private static BoardError invalidDate() {
    return BoardError.invalidInput(
        "O prazo é uma data AAAA-MM-DD que existe no calendário");
  }
}
