package dev.processplatform.process.graph.domain.model;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Chaves de dado: o nome pelo qual as expressões leem um nó
 * ({@code etapas.<chave>}) ou um campo dele, como no editor
 * ({@code data-keys.ts}).
 */
public final class DataKeys {

  /** Maior chave aceita; acima disso a expressão fica ilegível. */
  static final int LIMIT = 40;
  /** Nome da saída por onde a etapa seguiu ({@code etapas.<chave>.saida}). */
  static final String EXIT = "saida";
  /** Observação de quem agiu na etapa ({@code etapas.<chave>.parecer}). */
  static final String NOTE = "parecer";
  /** Chaves que o motor preenche em toda etapa; um campo não as usa. */
  public static final List<String> STEP_DATA = List.of(EXIT, NOTE);

  private static final Pattern FORMAT = Pattern.compile("^[a-z][a-z0-9_]*$");
  private static final Pattern ACCENTS = Pattern.compile("[\\u0300-\\u036f]");
  private static final Pattern WORD_SEPARATORS = Pattern.compile("[^a-z0-9]+");
  private static final Pattern STARTS_WITH_LETTER = Pattern.compile("^[a-z]");
  private static final String FALLBACK = "dado";
  private static final String SEPARATOR = "_";

  /**
   * Palavras que a linguagem de expressão reserva (lista da especificação do
   * CEL) e que por isso não servem de chave.
   */
  private static final Set<String> RESERVED = Set.of("as", "break", "const",
      "continue", "else", "false", "for", "function", "if", "import", "in",
      "let", "loop", "namespace", "null", "package", "return", "true", "var",
      "void", "while");

  private DataKeys() {
  }

  /** Formato certo, tamanho dentro do limite e fora das reservadas. */
  public static boolean isDataKey(String value) {
    return value != null && value.length() <= LIMIT
        && FORMAT.matcher(value).matches() && !RESERVED.contains(value);
  }

  /**
   * Chave sugerida para um nome: sem acento, em minúsculas e com {@code _} no
   * lugar do que não é letra nem dígito ("Valor do pedido" vira
   * {@code valor_do_pedido}).
   */
  public static String suggest(String label) {
    String plain = withoutAccents(label).toLowerCase(Locale.ROOT);
    String joined = String.join(SEPARATOR, wordsOf(plain));
    String named = STARTS_WITH_LETTER.matcher(joined).find()
        ? joined
        : FALLBACK + SEPARATOR + joined;
    String cut = withoutTrailingSeparators(
        named.substring(0, Math.min(named.length(), LIMIT)));
    return isDataKey(cut) ? cut : FALLBACK;
  }

  /**
   * A chave desejada ou, se já está em uso, ela com o primeiro número livre
   * no fim: {@code valor}, {@code valor_2}, {@code valor_3}.
   */
  public static String unique(String base, Set<String> taken) {
    if (!taken.contains(base)) {
      return base;
    }
    int count = 2;
    while (true) {
      String suffix = SEPARATOR + count;
      int room = Math.min(base.length(), LIMIT - suffix.length());
      String candidate = base.substring(0, room) + suffix;
      if (!taken.contains(candidate)) {
        return candidate;
      }
      count++;
    }
  }

  private static String withoutAccents(String text) {
    String decomposed = Normalizer.normalize(text, Normalizer.Form.NFD);
    return ACCENTS.matcher(decomposed).replaceAll("");
  }

  private static List<String> wordsOf(String text) {
    List<String> words = new ArrayList<>();
    for (String word : WORD_SEPARATORS.split(text)) {
      if (!word.isEmpty()) {
        words.add(word);
      }
    }
    return words;
  }

  private static String withoutTrailingSeparators(String key) {
    int end = key.length();
    while (end > 0 && key.charAt(end - 1) == '_') {
      end--;
    }
    return key.substring(0, end);
  }
}
