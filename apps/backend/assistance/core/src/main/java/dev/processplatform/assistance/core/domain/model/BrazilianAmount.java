package dev.processplatform.assistance.core.domain.model;

import java.math.BigDecimal;
import java.text.Normalizer;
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
  private static final Pattern DIGITS = Pattern
      .compile("[+-]?(?:[1-9]\\d{0,2}(?:\\.\\d{3})+|\\d+)(?:,\\d+)?");
  private static final Pattern ALMOST_DIGITS = Pattern
      .compile("[+-]?\\d[\\d.,]*");
  private static final Pattern PLAIN = Pattern.compile("-?\\d+");

  private static final Pattern WRITTEN = Pattern
      .compile("(?:r\\$\\s*+)?([\\d.,+-]*)\\s*(\\p{L}*)");

  private static final String THOUSAND = "mil";
  private static final Map<String, BigDecimal> SCALES = Map.of("",
      BigDecimal.ONE, THOUSAND, BigDecimal.valueOf(1_000), "milhão",
      BigDecimal.valueOf(1_000_000), "milhões", BigDecimal.valueOf(1_000_000));

  private BrazilianAmount() {
  }

  /**
   * O número canônico, com ponto decimal e sem milhar ("999.99"), ou vazio
   * quando o texto não é um número que se lê sem dúvida.
   */
  static Optional<String> canonical(String written) {
    Matcher parts = WRITTEN.matcher(normalized(written));
    if (!parts.matches()) {
      return Optional.empty();
    }
    String digits = parts.group(1);
    String scale = parts.group(2);
    if (digits.isEmpty() && scale.equals(THOUSAND)) {
      return Optional.of(plain(SCALES.get(THOUSAND)));
    }
    if (!DIGITS.matcher(digits).matches() || !SCALES.containsKey(scale)) {
      return Optional.empty();
    }
    BigDecimal number = new BigDecimal(
        digits.replace(".", "").replace(',', '.'));
    return Optional.of(plain(number.multiply(SCALES.get(scale))));
  }

  /** Parece um número que precisa ser interpretado, e não só dígitos. */
  static boolean resemblesAmount(String written) {
    String text = normalized(written);
    Matcher parts = WRITTEN.matcher(text);
    return parts.matches() && ALMOST_DIGITS.matcher(parts.group(1)).matches()
        && SCALES.containsKey(parts.group(2))
        && !PLAIN.matcher(text).matches();
  }

  /** O número canônico escrito em português, com vírgula decimal ("999,99"). */
  static String inPortuguese(String canonical) {
    return canonical.replace('.', ',');
  }

  /** Em minúsculas e com o acento num caractere só, como nas escalas. */
  private static String normalized(String written) {
    return Normalizer.normalize(written.strip(), Normalizer.Form.NFC)
        .toLowerCase(Locale.ROOT);
  }

  private static String plain(BigDecimal amount) {
    return amount.stripTrailingZeros().toPlainString();
  }
}
