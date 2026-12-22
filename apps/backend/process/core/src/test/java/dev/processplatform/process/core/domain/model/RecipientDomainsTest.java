package dev.processplatform.process.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import dev.processplatform.process.core.ProcessError;

class RecipientDomainsTest {

  private static ProcessError.Code refusal(List<String> domains) {
    return assertThrows(ProcessError.class, () -> RecipientDomains.of(domains))
        .code();
  }

  @Test
  void keepsTheDomainsInLowerCaseWithoutRepetition() {
    RecipientDomains domains = RecipientDomains
        .of(List.of(" Example.COM ", "parceiro.com.br", "example.com"));

    assertEquals(List.of("example.com", "parceiro.com.br"), domains.values());
  }

  @Test
  void acceptsAnyRecipientWhenTheListIsMissingOrEmpty() {
    assertTrue(RecipientDomains.of(null).isEmpty());
    assertTrue(RecipientDomains.of(List.of()).isEmpty());
    assertEquals(RecipientDomains.none(), RecipientDomains.of(List.of()));
  }

  @ParameterizedTest
  @ValueSource(strings = {"mail.exemplo.com.br", "xn--80ak6aa92e.com",
      "a-b.example.io", "1password.com"})
  void acceptsADomainName(String domain) {
    assertEquals(List.of(domain),
        RecipientDomains.of(List.of(domain)).values());
  }

  @ParameterizedTest
  @ValueSource(strings = {"exemplo", "-a.com", "a-.com", "a..com", "*.a.com",
      "a.123", "exa mple.com", "", "a.com.", "user@a.com"})
  void refusesWhatIsNotADomainName(String domain) {
    assertEquals(ProcessError.Code.INVALID_INPUT, refusal(List.of(domain)));
  }

  @Test
  void refusesALabelOrANameLongerThanTheLimits() {
    String longLabel = "a".repeat(64) + ".com";
    String longName = String.join(".", "a".repeat(63), "b".repeat(63),
        "c".repeat(63), "d".repeat(63)) + ".com";

    assertEquals(ProcessError.Code.INVALID_INPUT, refusal(List.of(longLabel)));
    assertEquals(ProcessError.Code.INVALID_INPUT, refusal(List.of(longName)));
  }

  @Test
  void refusesAMissingDomainInTheList() {
    assertEquals(ProcessError.Code.INVALID_INPUT,
        refusal(Arrays.asList("example.com", null)));
  }

  @Test
  void refusesMoreThanTwentyDomains() {
    List<String> domains = new ArrayList<>();
    for (int index = 0; index <= RecipientDomains.MAX_DOMAINS; index++) {
      domains.add("d" + index + ".example.com");
    }

    assertEquals(ProcessError.Code.INVALID_INPUT, refusal(domains));
  }
}
