package dev.processplatform.inference.langchain4j;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class TokenPricesTest {

  private static final TokenPrices PRICES = new TokenPrices(2_000_000,
      2_500_000, 100_000, 10_000_000);
  private static final TokenPrices TIERED = new TokenPrices(2_000_000,
      2_500_000, 100_000, 10_000_000,
      new TokenPrices.LongContext(272_000, 200, 150));

  @Test
  void chargesEachKindOfTokenAtItsPrice() {
    assertEquals(1790, PRICES.costMicros(1000, 400, 100, 50));
  }

  @Test
  void roundsAFractionOfAMicroUp() {
    assertEquals(1, PRICES.costMicros(1, 1, 0, 0));
  }

  @Test
  void neverChargesANegativeUncachedInput() {
    assertEquals(40, PRICES.costMicros(100, 400, 0, 0));
  }

  @Test
  void keepsTheNormalPriceAtTheLongContextLimit() {
    assertEquals(545_000, TIERED.costMicros(272_000, 0, 0, 100));
  }

  @Test
  void chargesTheLongContextPercentagesAboveTheLimit() {
    assertEquals(1_103_004, TIERED.costMicros(272_001, 0, 0, 1000));
  }

  @Test
  void boundsTheWholeInputAtTheDearestInputPrice() {
    assertEquals(3500, PRICES.ceilingMicros(1000, 100));
  }

  @Test
  void refusesAModelWithoutPrice() {
    assertThrows(IllegalArgumentException.class,
        () -> new TokenPrices(0, 0, 0, 10_000_000));
  }
}
