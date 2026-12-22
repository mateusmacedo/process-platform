package dev.processplatform.integration.consumer.adapters.out.http;

import static dev.processplatform.integration.core.support.TestAwait.awaitResult;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.Test;

import io.vertx.core.Future;
import io.vertx.core.dns.DnsClient;
import io.vertx.core.dns.DnsException;
import io.vertx.core.dns.DnsResponseCode;

class VertxAddressLookupTest {

  private final DnsClient dns = mock(DnsClient.class);
  private final VertxAddressLookup lookup = new VertxAddressLookup(dns);

  @Test
  void answersWithTheIpv4AddressesFollowedByTheIpv6Ones() {
    when(dns.resolveA("hooks.example.com")).thenReturn(
        Future.succeededFuture(List.of("93.184.216.34")));
    when(dns.resolveAAAA("hooks.example.com")).thenReturn(
        Future.succeededFuture(List.of("2606:4700:4700::1111")));

    assertEquals(List.of("93.184.216.34", "2606:4700:4700::1111"),
        lookup.addressesOf("hooks.example.com").await().indefinitely());
  }

  @Test
  void treatsANameThatDoesNotExistAsHavingNoAddresses() {
    when(dns.resolveA("nao-existe.example.com")).thenReturn(Future.failedFuture(
        new DnsException(DnsResponseCode.NXDOMAIN)));
    when(dns.resolveAAAA("nao-existe.example.com"))
        .thenReturn(Future.failedFuture(
            new DnsException(DnsResponseCode.NXDOMAIN)));

    assertEquals(List.of(),
        lookup.addressesOf("nao-existe.example.com").await().indefinitely());
  }

  @Test
  void failsOnAnyOtherDnsAnswerSoTheAttemptIsRepeated() {
    when(dns.resolveA("falha.example.com")).thenReturn(Future.failedFuture(
        new DnsException(DnsResponseCode.SERVFAIL)));
    when(dns.resolveAAAA("falha.example.com")).thenReturn(Future.failedFuture(
        new DnsException(DnsResponseCode.SERVFAIL)));

    var pending = lookup.addressesOf("falha.example.com");
    assertThrows(RuntimeException.class, () -> awaitResult(pending));
  }

}
