package dev.processplatform.assistance.core.domain.model;

import java.math.BigDecimal;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * O número como uma pessoa o escreve em português: "R$ 1.000,00", "mil" ou
 * "2 milhões".
 */
final class BrazilianAmount {

  // WHY: o primeiro grupo do milhar não começa em zero, senão "0.500" seria
  // lido como quinhentos.
  private static final Pattern WRITTEN = Pattern.compile("(?:r\\$\\s*)?"
      + "(?:([+-]?(?:[1-9]\\d{0,2}(?:\\.\\d{3})+|\\d+)(?:,\\d+)?)"
      + "(?:\\s*(mil|milhão|milhões))?|(mil))");

  private static final Map<String, BigDecimal> SCALES = Map.of("mil",
      BigDecimal.valueOf(1_000), "milhão", BigDecimal.valueOf(1_000_000),
      "milhões", BigDecimal.valueOf(1_000_000));

  private static final Pattern RESEMBLING = Pattern
      .compile("(?:r\\$\\s*)?[+-]?\\d[\\d.,]*(?:\\s*(?:mil|milhão|milhões))?");
  private static final Pattern PLAIN = Pattern.compile("-?\\d+");

  private BrazilianAmount() {
  }

  /**
   * O número canônico, com ponto decimal e sem milhar ("999.99"), ou vazio
   * quando o texto não é um número que se lê sem dúvida.
   */
  static Optional<String> canonical(String written) {
    Matcher parts = WRITTEN
        .matcher(written.strip().toLowerCase(Locale.ROOT));
    if (!parts.matches()) {
      return Optional.empty();
    }
    BigDecimal amount = parts.group(3) != null
        ? SCALES.get(parts.group(3))
        : scaled(parts.group(1), parts.group(2));
    return Optional.of(amount.stripTrailingZeros().toPlainString());
  }

  /** Parece um número que precisa ser interpretado, e não só dígitos. */
  static boolean resemblesAmount(String written) {
    String text = written.strip().toLowerCase(Locale.ROOT);
    return RESEMBLING.matcher(text).matches()
        && !PLAIN.matcher(text).matches();
  }

  /** O número canônico escrito em português, com vírgula decimal ("999,99"). */
  static String inPortuguese(String canonical) {
    return canonical.replace('.', ',');
  }

  private static BigDecimal scaled(String digits, String scale) {
    BigDecimal number = new BigDecimal(
        digits.replace(".", "").replace(',', '.'));
    return scale == null ? number : number.multiply(SCALES.get(scale));
  }
}
