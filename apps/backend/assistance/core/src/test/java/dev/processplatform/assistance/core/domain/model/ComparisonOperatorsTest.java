package dev.processplatform.assistance.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;

import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** As comparações por tipo de dado, as mesmas que o editor oferece. */
class ComparisonOperatorsTest {

  private static final List<String> OPTIONS = List.of("Serviço", "Produto");

  @ParameterizedTest
  @CsvSource({"number, >=, 1000.50", "number, <, -3", "date, <=, 2026-12-31",
      "checkbox, ==, false", "text, !=, Compras", "long-text, ==, Texto",
      "choice, ==, Serviço", "group, filled, ''"})
  void takesTheComparisonOfABranch(String type, String operator,
      String value) {
    assertDoesNotThrow(() -> ComparisonOperators
        .requireInBranch(data(type), operator, value));
  }

  @ParameterizedTest
  @CsvSource({"text, >, Compras", "choice, >=, Serviço",
      "checkbox, !=, true", "group, ==, 1", "list, filled, ''",
      "file, filled, ''", "number, '', 1", "number, filled, ''",
      "group, filled, 1"})
  void refusesAComparisonThatTheBranchDoesNotTake(String type,
      String operator, String value) {
    assertRefused(SuggestionFailure.OUT_OF_CONTRACT,
        () -> ComparisonOperators.requireInBranch(data(type), operator,
            value));
  }

  @ParameterizedTest
  @CsvSource({"number, >, 10", "date, ==, 2026-01-01", "checkbox, ==, true",
      "text, ==, Compras", "choice, !=, Produto", "long-text, filled, ''",
      "file, empty, ''", "list, filled, ''", "group, empty, ''"})
  void takesTheComparisonOfAField(String type, String operator,
      String value) {
    assertDoesNotThrow(() -> ComparisonOperators
        .requireInField(data(type), operator, value));
  }

  @ParameterizedTest
  @CsvSource({"long-text, ==, Texto", "number, filled, ''",
      "checkbox, >, true", "text, <, Compras"})
  void refusesAComparisonThatTheFieldDoesNotTake(String type,
      String operator, String value) {
    assertRefused(SuggestionFailure.OUT_OF_CONTRACT,
        () -> ComparisonOperators.requireInField(data(type), operator,
            value));
  }

  @ParameterizedTest
  @CsvSource({"number, 'R$ 5.000,00'", "number, 5e3", "number, ''",
      "date, 31/12/2026", "date, 2026-02-30", "checkbox, sim", "text, ' '"})
  void refusesAValueOfAnotherType(String type, String value) {
    assertRefused(SuggestionFailure.OUT_OF_CONTRACT,
        () -> ComparisonOperators.requireValue(data(type), value));
  }

  @ParameterizedTest
  @CsvSource({"choice, Outro"})
  void refusesAnOptionThatTheFieldDoesNotHave(String type, String value) {
    assertRefused(SuggestionFailure.UNKNOWN_DATA,
        () -> ComparisonOperators.requireValue(data(type), value));
  }

  private static OfferedData data(String type) {
    return new OfferedData("dado", type, OPTIONS);
  }

  private static void assertRefused(SuggestionFailure expected,
      Executable check) {
    RefusedProposal refused = assertThrows(RefusedProposal.class, check);
    assertEquals(expected, refused.reason());
  }
}
