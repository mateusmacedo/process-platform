package dev.processplatform.assistance.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class BrazilianAmountTest {

  @ParameterizedTest
  @CsvSource(delimiter = '|', value = {"1000 | 1000", "1.000 | 1000",
      "1.000,00 | 1000", "R$ 1.000 | 1000", "R$ 1.000,00 | 1000",
      "mil | 1000", "5 mil | 5000", "1 milhão | 1000000",
      "2 milhões | 2000000", "999,99 | 999.99", "-1000 | -1000",
      "1.234.567 | 1234567"})
  void readsTheWaysAPersonWritesAnAmount(String written, String canonical) {
    assertEquals(Optional.of(canonical), BrazilianAmount.canonical(written));
  }

  @Test
  void neverReadsOneThousandAsOne() {
    assertNotEquals(Optional.of("1"), BrazilianAmount.canonical("1.000"));
    assertEquals(Optional.of("1000"), BrazilianAmount.canonical("1.000"));
  }

  @ParameterizedTest
  @ValueSource(
      strings = {"0.500", "1000.5", "1.00", "10.00", "1.0000", "1,000,00",
          "mil e quinhentos", "abc", "", "R$", "1.000 reais"})
  void refusesWhatItCannotReadForSure(String written) {
    assertEquals(Optional.empty(), BrazilianAmount.canonical(written));
  }

  @ParameterizedTest
  @CsvSource(delimiter = '|', value = {"999.99 | 999,99", "1000 | 1000",
      "-1000.5 | -1000,5"})
  void writesTheCanonicalNumberInPortuguese(String canonical,
      String written) {
    assertEquals(written, BrazilianAmount.inPortuguese(canonical));
  }

  @ParameterizedTest
  @ValueSource(strings = {"1000", "999.99", "0.5", "-12.25", "1000000"})
  void readsBackWhatItWrites(String canonical) {
    String written = BrazilianAmount.inPortuguese(canonical);

    assertEquals(Optional.of(canonical), BrazilianAmount.canonical(written));
  }

  @Test
  void readsTheScaleWithTheAccentApart() {
    assertEquals(Optional.of("2000000"),
        BrazilianAmount.canonical("2 milho\u0303es"));
    assertTrue(BrazilianAmount.resemblesAmount("2 milho\u0303es"));
  }

  @Test
  void refusesALoneScaleOtherThanAThousandAndAnUnknownOne() {
    assertEquals(Optional.empty(), BrazilianAmount.canonical("milhão"));
    assertEquals(Optional.empty(), BrazilianAmount.canonical("2 bilhões"));
    assertEquals(Optional.empty(), BrazilianAmount.canonical(""));
    assertEquals(Optional.of("1000"), BrazilianAmount.canonical("R$ mil"));
  }
}
