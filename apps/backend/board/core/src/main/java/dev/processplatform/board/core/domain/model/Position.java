package dev.processplatform.board.core.domain.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Posição de um cartão na coluna: uma chave de índice fracionário, que ordena
 * como texto e sempre admite outra entre duas vizinhas.
 *
 * <p>
 * A chave começa pela parte inteira, cujo primeiro caractere ({@code a} a
 * {@code z} ou {@code A} a {@code Z}) diz o tamanho dela, e termina na parte
 * fracionária em base 62, que nunca acaba em zero. A primeira posição de uma
 * coluna vazia é {@code a0}.
 *
 * <p>
 * NOTE: porta o algoritmo de referência de índice fracionário
 * (github.com/rocicorp/fractional-indexing, licença CC0), só com o alfabeto
 * padrão.
 */
public record Position(String value) implements Comparable<Position> {

  /**
   * Tamanho máximo de uma chave.
   *
   * <p>
   * WHY: inserir sempre no mesmo ponto alonga a chave. Acima deste tamanho a
   * geração devolve vazio, e quem move o cartão redistribui as posições do
   * trecho com {@link #spread}.
   */
  public static final int MAX_LENGTH = 64;

  private static final String DIGITS = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz";
  private static final char ZERO_DIGIT = '0';
  private static final char LAST_DIGIT = 'z';
  private static final String FIRST_KEY = "a0";
  private static final String SMALLEST_INTEGER = "A" + "0".repeat(26);

  public Position {
    Objects.requireNonNull(value, "value");
    requireValidKey(value);
  }

  /** A posição do primeiro cartão de uma coluna vazia. */
  public static Position first() {
    return new Position(FIRST_KEY);
  }

  /**
   * A posição antes de {@code next}; vazia quando a chave ficaria longa demais.
   */
  public static Optional<Position> before(Position next) {
    Objects.requireNonNull(next, "next");
    return fitting(keyBefore(next.value));
  }

  /**
   * A posição depois de {@code previous}; vazia quando a chave ficaria longa
   * demais.
   */
  public static Optional<Position> after(Position previous) {
    Objects.requireNonNull(previous, "previous");
    return fitting(keyAfter(previous.value));
  }

  /**
   * A posição entre duas vizinhas, com {@code previous} antes de {@code next};
   * vazia quando a chave ficaria longa demais.
   */
  public static Optional<Position> between(Position previous, Position next) {
    requireAscending(previous, next);
    return fitting(keyBetween(previous.value, next.value));
  }

  /**
   * {@code count} posições em ordem entre {@code previous} e {@code next}, para
   * redistribuir um trecho da coluna. {@code previous} nulo é o começo da coluna,
   * e {@code next} nulo, o fim. Vazio quando alguma chave passaria de
   * {@link #MAX_LENGTH}.
   */
  public static Optional<List<Position>> spread(Position previous,
      Position next, int count) {
    if (count < 0) {
      throw new IllegalArgumentException(
          "a quantidade de posições não pode ser negativa: " + count);
    }
    if (previous != null && next != null) {
      requireAscending(previous, next);
    }
    String low = previous == null ? null : previous.value;
    String high = next == null ? null : next.value;
    List<Position> positions = new ArrayList<>();
    for (String key : keysBetween(low, high, count)) {
      if (key.length() > MAX_LENGTH) {
        return Optional.empty();
      }
      positions.add(new Position(key));
    }
    return Optional.of(List.copyOf(positions));
  }

  @Override
  public int compareTo(Position other) {
    return value.compareTo(other.value);
  }

  private static Optional<Position> fitting(String key) {
    if (key.length() > MAX_LENGTH) {
      return Optional.empty();
    }
    return Optional.of(new Position(key));
  }

  private static void requireAscending(Position previous, Position next) {
    Objects.requireNonNull(previous, "previous");
    Objects.requireNonNull(next, "next");
    if (previous.compareTo(next) >= 0) {
      throw new IllegalArgumentException(
          "a posição anterior precisa vir antes da seguinte: " + previous.value
              + " e " + next.value);
    }
  }

  private static void requireValidKey(String key) {
    if (key.isEmpty() || key.length() > MAX_LENGTH) {
      throw new IllegalArgumentException(
          "posição com tamanho inválido: " + key);
    }
    for (int index = 0; index < key.length(); index++) {
      if (DIGITS.indexOf(key.charAt(index)) < 0) {
        throw new IllegalArgumentException(
            "posição com caractere inválido: " + key);
      }
    }
    int integerLength = integerLength(key.charAt(0));
    if (integerLength > key.length()) {
      throw new IllegalArgumentException(
          "posição sem a parte inteira completa: " + key);
    }
    if (key.equals(SMALLEST_INTEGER)) {
      throw new IllegalArgumentException("posição reservada: " + key);
    }
    boolean hasFraction = key.length() > integerLength;
    if (hasFraction && key.charAt(key.length() - 1) == ZERO_DIGIT) {
      throw new IllegalArgumentException("posição terminada em zero: " + key);
    }
  }

  private static List<String> keysBetween(String low, String high, int count) {
    List<String> keys = new ArrayList<>();
    if (count == 0) {
      return keys;
    }
    if (count == 1) {
      keys.add(keyBetweenBounds(low, high));
      return keys;
    }
    if (high == null) {
      String key = keyBetweenBounds(low, null);
      keys.add(key);
      for (int added = 1; added < count; added++) {
        key = keyAfter(key);
        keys.add(key);
      }
      return keys;
    }
    if (low == null) {
      String key = keyBefore(high);
      keys.add(key);
      for (int added = 1; added < count; added++) {
        key = keyBefore(key);
        keys.add(key);
      }
      Collections.reverse(keys);
      return keys;
    }
    int lowerHalf = count / 2;
    String middle = keyBetween(low, high);
    keys.addAll(keysBetween(low, middle, lowerHalf));
    keys.add(middle);
    keys.addAll(keysBetween(middle, high, count - lowerHalf - 1));
    return keys;
  }

  private static String keyBetweenBounds(String low, String high) {
    if (low == null && high == null) {
      return FIRST_KEY;
    }
    if (low == null) {
      return keyBefore(high);
    }
    if (high == null) {
      return keyAfter(low);
    }
    return keyBetween(low, high);
  }

  private static String keyBefore(String next) {
    String integer = integerPart(next);
    String fraction = next.substring(integer.length());
    if (integer.equals(SMALLEST_INTEGER)) {
      return integer + midpoint("", fraction);
    }
    if (!fraction.isEmpty()) {
      return integer;
    }
    return decrementInteger(integer);
  }

  private static String keyAfter(String previous) {
    String integer = integerPart(previous);
    String fraction = previous.substring(integer.length());
    Optional<String> incremented = incrementInteger(integer);
    return incremented.orElseGet(() -> integer + midpoint(fraction, null));
  }

  private static String keyBetween(String previous, String next) {
    String previousInteger = integerPart(previous);
    String previousFraction = previous.substring(previousInteger.length());
    String nextInteger = integerPart(next);
    String nextFraction = next.substring(nextInteger.length());
    if (previousInteger.equals(nextInteger)) {
      return previousInteger + midpoint(previousFraction, nextFraction);
    }
    String incremented = incrementInteger(previousInteger).orElseThrow();
    if (incremented.compareTo(next) < 0) {
      return incremented;
    }
    return previousInteger + midpoint(previousFraction, null);
  }

  /**
   * Parte fracionária entre {@code low} e {@code high}, sem zero no fim;
   * {@code high} nulo é sem limite de cima.
   */
  private static String midpoint(String low, String high) {
    if (high != null) {
      int common = commonPrefixLength(low, high);
      if (common > 0) {
        return high.substring(0, common)
            + midpoint(suffixFrom(low, common), high.substring(common));
      }
    }
    int lowDigit = low.isEmpty() ? 0 : digitOf(low.charAt(0));
    int highDigit = high == null ? DIGITS.length() : digitOf(high.charAt(0));
    if (highDigit - lowDigit > 1) {
      int roundedHalf = (lowDigit + highDigit + 1) / 2;
      return String.valueOf(DIGITS.charAt(roundedHalf));
    }
    if (high != null && high.length() > 1) {
      return high.substring(0, 1);
    }
    return DIGITS.charAt(lowDigit) + midpoint(suffixFrom(low, 1), null);
  }

  /**
   * Quantos caracteres iniciais as duas partes têm iguais, com {@code low}
   * completado por zeros.
   */
  private static int commonPrefixLength(String low, String high) {
    int length = 0;
    while (length < high.length()
        && digitAtOrZero(low, length) == high.charAt(length)) {
      length++;
    }
    return length;
  }

  private static char digitAtOrZero(String key, int index) {
    if (index < key.length()) {
      return key.charAt(index);
    }
    return ZERO_DIGIT;
  }

  private static String suffixFrom(String key, int start) {
    if (start >= key.length()) {
      return "";
    }
    return key.substring(start);
  }

  private static int digitOf(char digit) {
    return DIGITS.indexOf(digit);
  }

  private static String integerPart(String key) {
    return key.substring(0, integerLength(key.charAt(0)));
  }

  /**
   * Tamanho da parte inteira: {@code a} marca 2 e cresce até {@code z}; {@code Z}
   * marca 2 e cresce até {@code A}.
   */
  private static int integerLength(char head) {
    if (head >= 'a' && head <= 'z') {
      return head - 'a' + 2;
    }
    if (head >= 'A' && head <= 'Z') {
      return 'Z' - head + 2;
    }
    throw new IllegalArgumentException("posição com início inválido: " + head);
  }

  /** O inteiro seguinte; vazio quando {@code integer} já é o maior. */
  private static Optional<String> incrementInteger(String integer) {
    char head = integer.charAt(0);
    for (int index = integer.length() - 1; index >= 1; index--) {
      int digit = digitOf(integer.charAt(index)) + 1;
      if (digit < DIGITS.length()) {
        String zeros = String.valueOf(ZERO_DIGIT)
            .repeat(integer.length() - 1 - index);
        return Optional
            .of(integer.substring(0, index) + DIGITS.charAt(digit) + zeros);
      }
    }
    if (head == 'z') {
      return Optional.empty();
    }
    char nextHead = head == 'Z' ? 'a' : (char) (head + 1);
    return Optional.of(nextHead
        + String.valueOf(ZERO_DIGIT).repeat(integerLength(nextHead) - 1));
  }

  /**
   * O inteiro anterior.
   *
   * <p>
   * NOTE: nunca recebe o menor inteiro, que {@link #keyBefore} trata antes.
   */
  private static String decrementInteger(String integer) {
    char head = integer.charAt(0);
    for (int index = integer.length() - 1; index >= 1; index--) {
      int digit = digitOf(integer.charAt(index)) - 1;
      if (digit >= 0) {
        String largestDigits = String.valueOf(LAST_DIGIT)
            .repeat(integer.length() - 1 - index);
        return integer.substring(0, index) + DIGITS.charAt(digit)
            + largestDigits;
      }
    }
    char previousHead = head == 'a' ? 'Z' : (char) (head - 1);
    return previousHead
        + String.valueOf(LAST_DIGIT).repeat(integerLength(previousHead) - 1);
  }
}
