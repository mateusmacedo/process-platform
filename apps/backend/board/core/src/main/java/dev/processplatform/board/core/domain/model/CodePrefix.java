package dev.processplatform.board.core.domain.model;

import java.util.Objects;
import java.util.regex.Pattern;

import dev.processplatform.board.core.BoardError;

/**
 * Prefixo do código dos cartões de um quadro, como {@code QD} em {@code QD-12}.
 */
public record CodePrefix(String value) {

  public static final String DEFAULT = "QD";

  private static final Pattern FORMAT = Pattern.compile("[A-Z][A-Z0-9]{0,5}");

  public CodePrefix {
    Objects.requireNonNull(value, "value");
    if (!FORMAT.matcher(value).matches()) {
      throw BoardError.invalidInput("O prefixo do código tem de 1 a 6 letras"
          + " maiúsculas ou números e começa por uma letra");
    }
  }

  public static CodePrefix standard() {
    return new CodePrefix(DEFAULT);
  }
}
