package dev.processplatform.assistance.core.domain.model;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * As comparações que cada tipo de dado aceita, as mesmas que o editor
 * oferece: na condição de um ramo e na regra de um campo.
 */
final class ComparisonOperators {

  private static final String EQUAL = "==";
  private static final String FILLED = "filled";
  private static final String EMPTY = "empty";

  /** Todas, na ordem em que a forma da resposta as lista. */
  static final List<String> CODES = List.of(EQUAL, "!=", ">", ">=", "<",
      "<=", FILLED, EMPTY);

  private static final Set<String> ONLY_EQUAL = Set.of(EQUAL);
  private static final Set<String> EQUALITY = Set.of(EQUAL, "!=");
  private static final Set<String> ORDER = Set.of(EQUAL, "!=", ">", ">=",
      "<", "<=");
  private static final Set<String> PRESENCE = Set.of(FILLED, EMPTY);

  private static final Set<String> TRUTH = Set.of("true", "false");
  private static final Pattern NUMBER = Pattern
      .compile("-?\\d{1,15}(\\.\\d{1,6})?");

  private ComparisonOperators() {
  }

  static void requireInBranch(OfferedData data, String operator,
      String value) {
    Set<String> accepted = switch (data.type()) {
      case StepBlocks.CHECKBOX -> ONLY_EQUAL;
      case StepBlocks.NUMBER, StepBlocks.DATE, StepBlocks.COMPUTED -> ORDER;
      case StepBlocks.TEXT, StepBlocks.LONG_TEXT, StepBlocks.CHOICE ->
        EQUALITY;
      case StepBlocks.GROUP -> PRESENCE;
      default -> Set.of();
    };
    require(accepted, data, operator, value);
  }

  static void requireInField(OfferedData data, String operator,
      String value) {
    Set<String> accepted = switch (data.type()) {
      case StepBlocks.CHECKBOX -> ONLY_EQUAL;
      case StepBlocks.NUMBER, StepBlocks.DATE -> ORDER;
      case StepBlocks.TEXT, StepBlocks.CHOICE -> EQUALITY;
      default -> PRESENCE;
    };
    require(accepted, data, operator, value);
  }

  private static void require(Set<String> accepted, OfferedData data,
      String operator, String value) {
    if (!accepted.contains(operator)) {
      throw new RefusedProposal(SuggestionFailure.OUT_OF_CONTRACT);
    }
    if (PRESENCE.contains(operator)) {
      requireThat(value.isEmpty());
    } else {
      requireValue(data, value);
    }
  }

  /** Recusa o valor que o dado nunca teria. */
  static void requireValue(OfferedData data, String value) {
    switch (data.type()) {
      case StepBlocks.NUMBER -> requireThat(NUMBER.matcher(value).matches());
      case StepBlocks.DATE -> requireThat(isDate(value));
      case StepBlocks.CHECKBOX -> requireThat(TRUTH.contains(value));
      case StepBlocks.CHOICE -> requireOption(data, value);
      default -> requireThat(!value.isBlank());
    }
  }

  private static void requireThat(boolean fits) {
    if (!fits) {
      throw new RefusedProposal(SuggestionFailure.OUT_OF_CONTRACT);
    }
  }

  private static void requireOption(OfferedData data, String value) {
    if (!data.options().contains(value)) {
      throw new RefusedProposal(SuggestionFailure.UNKNOWN_DATA);
    }
  }

  private static boolean isDate(String value) {
    try {
      LocalDate.parse(value);
      return true;
    } catch (DateTimeParseException notADate) {
      return false;
    }
  }
}
