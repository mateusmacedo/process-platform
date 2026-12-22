package dev.processplatform.integration.consumer.adapters.out.http;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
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

  static final String RESOURCE = "/reserved-ranges.txt";

  private static final List<Range> RANGES = loadRanges(
      ReservedRanges.class.getResourceAsStream(RESOURCE));

  private ReservedRanges() {
  }

  static List<Range> loadRanges(InputStream source) {
    if (source == null) {
      throw new IllegalStateException(
          "faixas reservadas ausentes: " + RESOURCE);
    }
    try (BufferedReader reader = new BufferedReader(
        new InputStreamReader(source, StandardCharsets.UTF_8))) {
      return parse(reader.lines().toList());
    } catch (IOException unreadable) {
      throw new IllegalStateException(
          "faixas reservadas ilegíveis: " + RESOURCE, unreadable);
    }
  }

  static List<Range> parse(List<String> lines) {
    List<Range> ranges = new ArrayList<>();
    for (int index = 0; index < lines.size(); index++) {
      String entry = withoutComment(lines.get(index)).trim();
      if (!entry.isEmpty()) {
        ranges.add(Range.of(entry, index + 1));
      }
    }
    return List.copyOf(ranges);
  }

  private static String withoutComment(String line) {
    int hash = line.indexOf('#');
    return hash < 0 ? line : line.substring(0, hash);
  }

  static boolean contains(InetAddress address) {
    byte[] bytes = unmapped(address.getAddress());
    return RANGES.stream().anyMatch(range -> range.covers(bytes));
  }

  /**
   * O IPv4 mapeado ({@code ::ffff:a.b.c.d}) vira o IPv4 dele, para cair nas
   * faixas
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

    static Range of(String cidr, int lineNumber) {
      String[] parts = cidr.split("/");
      if (parts.length != 2) {
        throw malformed(lineNumber, cidr);
      }
      byte[] network = literal(parts[0], lineNumber, cidr);
      int prefix = prefixOf(parts[1], lineNumber, cidr);
      if (prefix > network.length * 8) {
        throw malformed(lineNumber, cidr);
      }
      return new Range(network, prefix);
    }

    private static int prefixOf(String text, int lineNumber, String cidr) {
      try {
        int prefix = Integer.parseInt(text);
        if (prefix < 0) {
          throw malformed(lineNumber, cidr);
        }
        return prefix;
      } catch (NumberFormatException notANumber) {
        throw malformed(lineNumber, cidr, notANumber);
      }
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

    private static byte[] literal(String address, int lineNumber, String cidr) {
      try {
        return InetAddress.getByName(address).getAddress();
      } catch (UnknownHostException malformedAddress) {
        throw malformed(lineNumber, cidr, malformedAddress);
      }
    }

    private static IllegalStateException malformed(int lineNumber,
        String cidr) {
      return new IllegalStateException(
          "faixa reservada inválida na linha " + lineNumber + ": " + cidr);
    }

    private static IllegalStateException malformed(int lineNumber, String cidr,
        Throwable cause) {
      return new IllegalStateException(
          "faixa reservada inválida na linha " + lineNumber + ": " + cidr,
          cause);
    }

    @Override
    public boolean equals(Object other) {
      return other instanceof Range(var otherNetwork, var otherPrefix)
          && prefix == otherPrefix && Arrays.equals(network, otherNetwork);
    }

    @Override
    public int hashCode() {
      return 31 * Arrays.hashCode(network) + prefix;
    }

    @Override
    public String toString() {
      return "Range[network=" + Arrays.toString(network) + ", prefix=" + prefix
          + "]";
    }
  }
}
