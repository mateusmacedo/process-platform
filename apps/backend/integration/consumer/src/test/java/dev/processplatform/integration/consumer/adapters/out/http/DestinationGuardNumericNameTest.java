package dev.processplatform.integration.consumer.adapters.out.http;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

class DestinationGuardNumericNameTest {

  // NOTE: a regex anterior de nome numérico, mantida só como oráculo: o
  // resultado de isNumericName tem de ser igual ao dela em todos os casos.
  private static final Pattern PREVIOUS_RULE = Pattern.compile(
      "(?i)(?:0x[\\da-f]+|\\d+)(?:\\.(?:0x[\\da-f]+|\\d+))*");

  private static final List<String> HOSTS = List.of(
      "", "0x", "0x7f.1", "0X7F.1", "0xABC.0x1f", "1..2", "1.2.3.4.",
      "1.", ".1", "1.2.3.4", "999999999999", "08.1", "0x.1", "7f.1", "1.0xZ",
      "1.a", "a.1", "example", "123", "0x7F.1.2.3", "0xg.1");

  @Test
  void agreesWithThePreviousRuleOnEveryHost() {
    for (String host : HOSTS) {
      assertEquals(PREVIOUS_RULE.matcher(host).matches(),
          DestinationGuard.isNumericName(host), host);
    }
  }

  @Test
  void acceptsTheHexAndDecimalLabelsOfANumericHost() {
    assertTrue(DestinationGuard.isNumericName("0x7f.1"));
    assertTrue(DestinationGuard.isNumericName("0XABC.0x1f.2"));
  }
}
