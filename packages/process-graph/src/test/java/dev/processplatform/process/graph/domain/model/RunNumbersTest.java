package dev.processplatform.process.graph.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class RunNumbersTest {

  @Test
  void writesNumbersAsThePanelDoes() {
    assertEquals("0", RunNumbers.text(-0.0));
    assertEquals("1500", RunNumbers.text(1500.0));
    assertEquals("-0.25", RunNumbers.text(-0.25));
    assertEquals("0.1", RunNumbers.text(0.1));
    assertEquals("123456789012345680000",
        RunNumbers.text(1.2345678901234568e20));
  }

  @Test
  void writesVeryLargeAndVerySmallNumbersInScientificNotation() {
    assertEquals("1e+21", RunNumbers.text(1e21));
    assertEquals("-1.5e+22", RunNumbers.text(-1.5e22));
    assertEquals("1.5e-7", RunNumbers.text(1.5e-7));
  }
}
