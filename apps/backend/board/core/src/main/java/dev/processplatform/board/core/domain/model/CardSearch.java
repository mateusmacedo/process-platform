package dev.processplatform.board.core.domain.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.regex.Pattern;

import dev.processplatform.board.core.BoardError;

/**
 * Busca de cartões de um quadro pelo título e pelo código ({@code QD-12}): o
 * cartão entra quando tem todas as palavras, sem contar acentos e maiúsculas,
 * como a busca do painel. Sem palavras, cada cartão entra.
 */
public record CardSearch(List<String> words, CodePrefix prefix) {

  public static final int QUERY_MAX_LENGTH = 200;

  private static final Pattern SPACES = Pattern.compile("\\s+");

  public CardSearch {
    words = List.copyOf(words);
    Objects.requireNonNull(prefix, "prefix");
  }

  /** NOTE: {@code query} nulo ou em branco é a busca que aceita todos. */
  public static CardSearch of(String query, CodePrefix prefix) {
    String text = Text.optional(query);
    if (text.length() > QUERY_MAX_LENGTH) {
      throw BoardError.invalidInput("A busca tem no máximo "
          + QUERY_MAX_LENGTH + " caracteres");
    }
    List<String> words = new ArrayList<>();
    for (String word : SPACES.split(Text.key(text))) {
      if (!word.isEmpty()) {
        words.add(word);
      }
    }
    return new CardSearch(words, prefix);
  }

  public boolean matches(Card card) {
    String searchable = Text.key(card.title() + " " + card.code(prefix));
    for (String word : words) {
      if (!searchable.contains(word)) {
        return false;
      }
    }
    return true;
  }
}
