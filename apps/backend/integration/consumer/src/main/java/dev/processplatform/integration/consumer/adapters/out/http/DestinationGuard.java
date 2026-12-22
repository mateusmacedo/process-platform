package dev.processplatform.integration.consumer.adapters.out.http;

import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

import dev.processplatform.integration.core.domain.model.WebhookUrl;
import io.smallrye.mutiny.Uni;

/**
 * A proteção de destino de uma entrega (ADR 0048). Confere, nesta ordem: o
 * esquema e a porta, antes de qualquer resolução; o nome, que não pode ser um
 * número disfarçado; a resolução; e cada endereço resolvido contra as faixas
 * reservadas. O resultado é o endereço a conectar, que o envio fixa.
 *
 * <p>
 * WHY: a conexão vai ao endereço conferido, e o nome original segue no
 * cabeçalho
 * {@code Host} e no SNI. Conferir o nome e depois conectar pelo nome deixaria
 * uma janela em que o DNS responde outro endereço. Um destino que não passa é
 * recusado de uma vez, sem nova tentativa; a falha da resolução volta como
 * falha de rede, que a tentativa repete.
 *
 * <p>
 * NOTE: a lista de destinos liberados (sem a conferência) só vale na etapa
 * {@code local}; nas outras etapas ela é ignorada.
 */
public final class DestinationGuard {

  static final String REFUSED = "destino_recusado";
  static final String UNREACHABLE = "dns_indisponivel";

  private static final Pattern IPV4 = Pattern.compile(
      "(?:0|[1-9]\\d{0,2})(?:\\.(?:0|[1-9]\\d{0,2})){3}");
  private static final Pattern IPV6 = Pattern.compile("[0-9A-Fa-f:.]+");
  private static final Pattern NUMERIC_PART = Pattern.compile(
      "(?i)(?:0x[\\da-f]+|\\d+)");

  public sealed interface Verdict permits Pinned, Refused, Unreachable {
  }

  /**
   * O destino passou; {@code address} é o endereço a conectar, e {@code host} vai
   * no cabeçalho Host.
   */
  public record Pinned(String host, int port, boolean tls, String address)
      implements
        Verdict {
  }

  public record Refused(String code) implements Verdict {
  }

  public record Unreachable(String reason) implements Verdict {
  }

  private final AddressLookup lookup;
  private final boolean local;
  private final Set<String> allowlist;

  DestinationGuard(AddressLookup lookup, boolean local, Set<String> allowlist) {
    this.lookup = Objects.requireNonNull(lookup, "lookup");
    this.local = local;
    this.allowlist = local ? Set.copyOf(allowlist) : Set.of();
  }

  public static DestinationGuard of(io.vertx.core.Vertx vertx, String stage,
      Set<String> allowlist) {
    return new DestinationGuard(new VertxAddressLookup(vertx),
        "local".equals(stage), normalized(allowlist));
  }

  public Uni<Verdict> check(WebhookUrl url) {
    URI uri;
    try {
      uri = URI.create(url.value());
    } catch (IllegalArgumentException malformed) {
      return Uni.createFrom().item(new Refused(REFUSED));
    }
    boolean tls = "https".equalsIgnoreCase(uri.getScheme());
    boolean plain = "http".equalsIgnoreCase(uri.getScheme());
    if (!tls && !(plain && local)) {
      return Uni.createFrom().item(new Refused(REFUSED));
    }
    String host = hostOf(uri);
    int defaultPort = tls ? 443 : 80;
    int port = uri.getPort() == -1 ? defaultPort : uri.getPort();
    if (host.isEmpty()) {
      return Uni.createFrom().item(new Refused(REFUSED));
    }
    if (allowlist.contains(host + ":" + port)) {
      return Uni.createFrom().item(new Pinned(host, port, tls, host));
    }
    if (port != 80 && port != 443) {
      return Uni.createFrom().item(new Refused(REFUSED));
    }
    if (IPV4.matcher(host).matches()) {
      return Uni.createFrom().item(literal(host, port, tls));
    }
    if (host.contains(":")) {
      return Uni.createFrom().item(literal(host, port, tls));
    }
    if (isNumericName(host)) {
      return Uni.createFrom().item(new Refused(REFUSED));
    }
    return lookup.addressesOf(host)
        .map(addresses -> verdictOf(host, port, tls, addresses))
        .onFailure().recoverWithItem(new Unreachable(UNREACHABLE));
  }

  static boolean isNumericName(String host) {
    return Arrays.stream(host.split("\\.", -1))
        .allMatch(part -> NUMERIC_PART.matcher(part).matches());
  }

  private static Verdict verdictOf(String host, int port, boolean tls,
      List<String> addresses) {
    if (addresses.isEmpty() || addresses.stream()
        .anyMatch(DestinationGuard::isReserved)) {
      return new Refused(REFUSED);
    }
    return new Pinned(host, port, tls, addresses.get(0));
  }

  private static Verdict literal(String host, int port, boolean tls) {
    return isReserved(host)
        ? new Refused(REFUSED)
        : new Pinned(host, port, tls, host);
  }

  /**
   * Confere um endereço, literal ou resolvido. O que não é IP, ou que não
   * decodifica sem consultar o DNS, conta como reservado: nunca se resolve nada
   * aqui.
   */
  private static boolean isReserved(String text) {
    try {
      return ReservedRanges.contains(addressOf(text));
    } catch (IllegalArgumentException | UnknownHostException malformed) {
      return true;
    }
  }

  private static InetAddress addressOf(String text)
      throws UnknownHostException {
    if (IPV4.matcher(text).matches()) {
      String[] octets = text.split("\\.");
      byte[] bytes = new byte[4];
      for (int index = 0; index < 4; index++) {
        int value = Integer.parseInt(octets[index]);
        if (value > 255) {
          throw new IllegalArgumentException("octeto fora de 0 a 255");
        }
        bytes[index] = (byte) value;
      }
      return InetAddress.getByAddress(bytes);
    }
    if (text.contains(":") && IPV6.matcher(text).matches()) {
      return InetAddress.getByName(text);
    }
    throw new IllegalArgumentException("não é um endereço IP");
  }

  private static String hostOf(URI uri) {
    String host = uri.getHost();
    if (host == null) {
      return "";
    }
    String bare = host.startsWith("[") && host.endsWith("]")
        ? host.substring(1, host.length() - 1)
        : host;
    return bare.toLowerCase(Locale.ROOT);
  }

  private static Set<String> normalized(Set<String> entries) {
    return entries.stream()
        .map(entry -> entry.strip().toLowerCase(Locale.ROOT))
        .filter(entry -> !entry.isEmpty())
        .collect(java.util.stream.Collectors.toUnmodifiableSet());
  }
}
