package dev.processplatform.assistance.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class MonthlySpendTest {

  @Test
  void tellsHowMuchOfTheLimitIsCommitted() {
    assertEquals(80, new MonthlySpend(8_000_000, 10_000_000).usedPercent());
  }

  @Test
  void roundsTheCommittedPercentDown() {
    assertEquals(33, new MonthlySpend(1, 3).usedPercent());
  }

  @Test
  void countsNoRoomAsEverythingUsed() {
    assertEquals(100, new MonthlySpend(0, 0).usedPercent());
  }
}
