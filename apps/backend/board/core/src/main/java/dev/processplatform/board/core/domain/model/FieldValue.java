package dev.processplatform.board.core.domain.model;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.regex.Pattern;

/**
 * O valor de um campo de cartão como o núcleo o guarda: texto (também a data e
 * a opção), número decimal em {@link BigDecimal} ou sim ou não em
 * {@link Boolean}.
 *
 * <p>
 * NOTE: o número fica sem zeros à direita e sem expoente negativo de escala,
 * para {@code 10}, {@code 10.0} e {@code 1E+1} serem o mesmo valor.
 */
final class FieldValue {

  private static final Pattern DATE = Pattern.compile("\\d{4}-\\d{2}-\\d{2}");

  private FieldValue() {
  }

  static boolean isSimple(Object value) {
    return value instanceof String || value instanceof Boolean
        || value instanceof Number;
  }

  /**
   * O valor no formato do núcleo; recusa o que não é texto, número ou sim ou não.
   */
  static Object normalized(Object value) {
    if (value instanceof String || value instanceof Boolean) {
      return value;
    }
    if (value instanceof Number number) {
      return decimal(number);
    }
    throw new IllegalArgumentException(
        "valor de campo fora dos tipos aceitos: " + value);
  }

  static boolean isDate(String text) {
    if (!DATE.matcher(text).matches()) {
      return false;
    }
    try {
      LocalDate.parse(text);
      return true;
    } catch (DateTimeParseException invalid) {
      return false;
    }
  }

  private static BigDecimal decimal(Number number) {
    BigDecimal decimal = number instanceof BigDecimal exact
        ? exact
        : new BigDecimal(number.toString());
    BigDecimal stripped = decimal.stripTrailingZeros();
    if (stripped.scale() < 0) {
      return stripped.setScale(0);
    }
    return stripped;
  }
}
