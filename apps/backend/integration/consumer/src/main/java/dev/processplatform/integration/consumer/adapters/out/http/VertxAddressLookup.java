package dev.processplatform.integration.consumer.adapters.out.http;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;

import io.smallrye.mutiny.Uni;
import io.vertx.core.Future;
import io.vertx.core.Vertx;
import io.vertx.core.dns.DnsClient;
import io.vertx.core.dns.DnsException;
import io.vertx.core.dns.DnsResponseCode;

/**
 * A resolução pelo cliente de DNS do Vert.x, assíncrona, sem bloquear o event
 * loop. O cliente usa os servidores de {@code /etc/resolv.conf}, como o Netty
 * faz por padrão.
 *
 * <p>
 * WHY: {@code InetAddress.getByName} bloquearia a thread do event loop, e o
 * cliente do Vert.x já vem no BOM do Quarkus, sem dependência nova (ADR 0048,
 * decisão 1).
 */
final class VertxAddressLookup implements AddressLookup {

  private final DnsClient dns;

  VertxAddressLookup(Vertx vertx) {
    this(Objects.requireNonNull(vertx, "vertx").createDnsClient());
  }

  VertxAddressLookup(DnsClient dns) {
    this.dns = Objects.requireNonNull(dns, "dns");
  }

  @Override
  public Uni<List<String>> addressesOf(String host) {
    return Uni.combine().all()
        .unis(lookup(dns::resolveA, host), lookup(dns::resolveAAAA, host))
        .asTuple()
        .map(tuple -> {
          List<String> addresses = new ArrayList<>(tuple.getItem1());
          addresses.addAll(tuple.getItem2());
          return addresses;
        });
  }

  private static Uni<List<String>> lookup(
      Function<String, Future<List<String>>> resolver, String host) {
    return Uni.createFrom()
        .completionStage(() -> resolver.apply(host).toCompletionStage())
        .onFailure(DnsException.class)
        .recoverWithUni(failure -> nameMissing(failure)
            ? Uni.createFrom().item(List.of())
            : Uni.createFrom().failure(failure));
  }

  private static boolean nameMissing(DnsException failure) {
    return failure.code() == DnsResponseCode.NXDOMAIN;
  }
}
