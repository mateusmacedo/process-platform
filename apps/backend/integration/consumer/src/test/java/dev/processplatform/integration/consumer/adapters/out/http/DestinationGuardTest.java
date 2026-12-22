package dev.processplatform.integration.consumer.adapters.out.http;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import dev.processplatform.integration.core.domain.model.WebhookUrl;
import io.smallrye.mutiny.Uni;
import io.vertx.core.Vertx;

class DestinationGuardTest {

  private static final DestinationGuard.Refused REFUSED = new DestinationGuard.Refused(
      DestinationGuard.REFUSED);

  private final Map<String, List<String>> answers = Map.of(
      "hooks.example.com", List.of("93.184.216.34"),
      "mixed.example.com", List.of("93.184.216.34", "10.0.0.5"),
      "v6.example.com", List.of("93.184.216.34", "2606:4700:4700::1111"),
      "private.example.com", List.of("127.0.0.1"),
      "octeto.example.com", List.of("300.1.1.1"),
      "texto.example.com", List.of("não é um IP"),
      "v6ruim.example.com", List.of("g::1"));
  private final List<String> lookups = new ArrayList<>();
  private boolean dnsDown;

  private final AddressLookup lookup = host -> {
    lookups.add(host);
    if (dnsDown) {
      return Uni.createFrom().failure(new IllegalStateException("timeout"));
    }
    return Uni.createFrom().item(answers.getOrDefault(host, List.of()));
  };

  @Test
  void pinsThePublicAddressAndKeepsTheNameForTheHostHeader() {
    DestinationGuard.Verdict verdict = check(
        https("https://hooks.example.com/in"),
        false, Set.of());

    assertEquals(new DestinationGuard.Pinned("hooks.example.com", 443, true,
        "93.184.216.34"), verdict);
  }

  @Test
  void refusesAHostThatResolvesToLoopback() {
    assertEquals(REFUSED, check(https("https://private.example.com/in"),
        false, Set.of()));
  }

  @Test
  void refusesARebindingAnswerThatMixesAPublicAndAPrivateAddress() {
    assertEquals(REFUSED, check(https("https://mixed.example.com/in"), false,
        Set.of()));
  }

  @Test
  void pinsTheFirstAddressWhenEveryAddressIsPublic() {
    DestinationGuard.Verdict verdict = check(https("https://v6.example.com/in"),
        false, Set.of());

    assertEquals("93.184.216.34",
        assertInstanceOf(DestinationGuard.Pinned.class, verdict).address());
  }

  @Test
  void refusesANameThatDoesNotExist() {
    assertEquals(REFUSED, check(https("https://nao-existe.example.com/in"),
        false, Set.of()));
  }

  @Test
  void reportsAResolutionFailureAsUnreachable() {
    dnsDown = true;

    DestinationGuard.Verdict verdict = check(
        https("https://hooks.example.com/in"),
        false, Set.of());

    assertEquals(new DestinationGuard.Unreachable(DestinationGuard.UNREACHABLE),
        verdict);
  }

  @Test
  void refusesAPortOtherThanEightyAndFourForty() {
    assertEquals(REFUSED, check(https("https://hooks.example.com:8443/in"),
        false, Set.of()));
    assertTrue(lookups.isEmpty(), "a porta é conferida antes da resolução");
  }

  @Test
  void refusesPlainHttpOutsideTheLocalStage() {
    assertEquals(REFUSED, check(new WebhookUrl("http://hooks.example.com/in"),
        false, Set.of()));
  }

  @Test
  void allowsPlainHttpOnlyInTheLocalStage() {
    DestinationGuard.Verdict verdict = check(
        new WebhookUrl("http://hooks.example.com/in"), true, Set.of());

    assertEquals(new DestinationGuard.Pinned("hooks.example.com", 80, false,
        "93.184.216.34"), verdict);
  }

  @Test
  void refusesAnUnknownScheme() {
    assertEquals(REFUSED, check(new WebhookUrl("ftp://hooks.example.com/in"),
        true, Set.of()));
  }

  @Test
  void refusesNumericNamesWithoutAskingTheResolver() {
    assertEquals(REFUSED, check(https("https://2130706433/"), false, Set.of()));
    assertEquals(REFUSED, check(https("https://127.1/"), false, Set.of()));
    assertEquals(REFUSED, check(https("https://0x7f.0.0.1/"), false, Set.of()));
    assertTrue(lookups.isEmpty());
  }

  @Test
  void refusesAReservedIpv4Literal() {
    assertEquals(REFUSED, check(https("https://127.0.0.1/"), false, Set.of()));
    assertEquals(REFUSED, check(https("https://169.254.169.254/latest"), false,
        Set.of()));
    assertTrue(lookups.isEmpty());
  }

  @Test
  void refusesAnIpv4LiteralThatIsNotCanonical() {
    assertEquals(REFUSED, check(https("https://010.0.0.1/"), false, Set.of()));
    assertEquals(REFUSED, check(https("https://300.1.1.1/"), false, Set.of()));
  }

  @Test
  void pinsAPublicIpv4Literal() {
    assertEquals(new DestinationGuard.Pinned("93.184.216.34", 443, true,
        "93.184.216.34"),
        check(https("https://93.184.216.34/"), false,
            Set.of()));
  }

  @Test
  void refusesReservedAndAcceptsPublicIpv6Literals() {
    assertEquals(REFUSED, check(https("https://[::1]/"), false, Set.of()));
    assertEquals(REFUSED, check(https("https://[fe80::1]/"), false, Set.of()));
    assertEquals(new DestinationGuard.Pinned("2606:4700:4700::1111", 443, true,
        "2606:4700:4700::1111"),
        check(https("https://[2606:4700:4700::1111]/"),
            false, Set.of()));
  }

  @Test
  void refusesAMalformedUrl() {
    assertEquals(REFUSED, check(new WebhookUrl("https://[bad/in"), false,
        Set.of()));
  }

  @Test
  void normalizesTheHostNameBeforeResolving() {
    assertEquals("hooks.example.com",
        assertInstanceOf(DestinationGuard.Pinned.class,
            check(https("https://HOOKS.example.com/in"), false, Set.of()))
            .host());
  }

  @Test
  void localAllowlistSkipsTheChecksForTheListedDestination() {
    DestinationGuard.Verdict verdict = check(
        new WebhookUrl("http://127.0.0.1:8080/in"), true,
        Set.of("127.0.0.1:8080"));

    assertEquals(new DestinationGuard.Pinned("127.0.0.1", 8080, false,
        "127.0.0.1"), verdict);
    assertTrue(lookups.isEmpty());
  }

  @Test
  void theAllowlistIsIgnoredOutsideTheLocalStage() {
    assertEquals(REFUSED, check(https("https://127.0.0.1:8443/in"), false,
        Set.of("127.0.0.1:8443")));
  }

  @Test
  void refusesAnAnswerThatIsNotAUsableAddress() {
    assertEquals(REFUSED, check(https("https://octeto.example.com/in"), false,
        Set.of()));
    assertEquals(REFUSED, check(https("https://texto.example.com/in"), false,
        Set.of()));
    assertEquals(REFUSED, check(https("https://v6ruim.example.com/in"), false,
        Set.of()));
  }

  @Test
  void theFactoryNormalizesTheAllowlistAndReadsTheStage() {
    Vertx vertx = Vertx.vertx();
    try {
      DestinationGuard local = DestinationGuard.of(vertx, "local",
          Set.of(" Localhost:8080 ", " "));
      assertEquals(new DestinationGuard.Pinned("localhost", 8080, false,
          "localhost"),
          local.check(new WebhookUrl("http://localhost:8080/in"))
              .await().indefinitely());
      DestinationGuard remote = DestinationGuard.of(vertx, "prod",
          Set.of("localhost:8080"));
      assertEquals(REFUSED,
          remote.check(new WebhookUrl("http://localhost:8080/in"))
              .await().indefinitely());
    } finally {
      vertx.close();
    }
  }

  private DestinationGuard.Verdict check(WebhookUrl url, boolean local,
      Set<String> allowlist) {
    return new DestinationGuard(lookup, local, allowlist).check(url)
        .await().indefinitely();
  }

  private static WebhookUrl https(String value) {
    return new WebhookUrl(value);
  }
}
