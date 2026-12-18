package dev.playground.integration.consumer.adapters.out.http;

import java.net.InetAddress;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/**
 * As faixas que a entrega nunca alcança (ADR 0048): a lista de faixas
 * reservadas do {@code safeurl} v0.2.6, a mesma que o conector HTTP do
 * {@code activity-worker} usa, portada como dados. Um endereço IPv4 mapeado em
 * IPv6 é conferido como IPv4.
 *
 * <p>
 * WHY: a lista é de dados, para que a regra seja a mesma nas duas linguagens e
 * para que cada faixa tenha um teste próprio, com o endereço que a prova. Os
 * endereços de uso especial do IANA estão aqui, e também o endereço de
 * metadados da nuvem, que o IANA não lista.
 */
final class ReservedRanges {

  private static final List<Range> RANGES = Arrays.stream(new String[]{
      "10.0.0.0/8", "172.16.0.0/12", "192.168.0.0/16", "127.0.0.0/8",
      "0.0.0.0/8", "169.254.0.0/16", "192.0.0.0/24", "192.0.2.0/24",
      "198.51.100.0/24", "203.0.113.0/24", "192.88.99.0/24", "198.18.0.0/15",
      "224.0.0.0/4", "240.0.0.0/4", "255.255.255.255/32", "100.64.0.0/10",
      "::/96", "::ffff:0:0:0/96", "::1/128", "100::/64", "2001::/23",
      "2001:2::/48", "2001:db8::/32", "2001::/32", "fc00::/7", "fe80::/10",
      "ff00::/8", "2002::/16", "64:ff9b::/96", "64:ff9b:1::/48", "5f00::/16",
      "2001:10::/28", "2001:20::/28", "3fff::/20", "100:0:0:1::/64", "::/3",
      "4000::/2", "8000::/1", "168.63.129.16/32"})
      .map(Range::of)
      .toList();

  private ReservedRanges() {
  }

  static boolean contains(InetAddress address) {
    byte[] bytes = unmapped(address.getAddress());
    return RANGES.stream().anyMatch(range -> range.covers(bytes));
  }

  /**
   * O IPv4 mapeado ({@code ::ffff:a.b.c.d}) vira o IPv4 dele, para cair nas faixas
   * de IPv4. O SIIT ({@code ::ffff:0:a.b.c.d}) não é mapeado e segue as faixas de
   * IPv6.
   */
  private static byte[] unmapped(byte[] bytes) {
    boolean mapped = bytes.length == 16 && Arrays.equals(bytes, 0, 10,
        new byte[10], 0, 10) && bytes[10] == (byte) 0xff
        && bytes[11] == (byte) 0xff;
    return mapped ? Arrays.copyOfRange(bytes, 12, 16) : bytes;
  }

  private record Range(byte[] network, int prefix) {

    private Range {
      Objects.requireNonNull(network, "network");
    }

    static Range of(String cidr) {
      String[] parts = cidr.split("/");
      byte[] network = literal(parts[0]);
      return new Range(network, Integer.parseInt(parts[1]));
    }

    boolean covers(byte[] address) {
      if (address.length != network.length) {
        return false;
      }
      int bits = prefix;
      for (int index = 0; bits > 0; index++, bits -= 8) {
        int mask = bits >= 8 ? 0xff : (0xff << (8 - bits)) & 0xff;
        if (((address[index] ^ network[index]) & mask) != 0) {
          return false;
        }
      }
      return true;
    }

    /** Só para os literais das faixas, que são endereços e nunca nomes. */
    private static byte[] literal(String address) {
      try {
        return InetAddress.getByName(address).getAddress();
      } catch (java.net.UnknownHostException malformed) {
        throw new IllegalStateException(
            "faixa reservada mal formada: " + address,
            malformed);
      }
    }
  }
}
