package dev.processplatform.process.graph.domain.model;

import java.util.regex.Pattern;

/**
 * Conferência de um campo de texto por API (ADR 0054): a conexão chamada, o
 * caminho com o lugar do valor, a mensagem da recusa e o que fazer quando a
 * API não responde.
 *
 * <p>
 * NOTE: os textos ficam como vieram do desenho, para a validação apontar o que
 * está errado; só o {@code whenUnavailable} em branco vira {@code allow}.
 */
public record FieldCheck(String connectionId, String path, String message,
    String whenUnavailable) {

  public static final String ALLOW = "allow";
  public static final String BLOCK = "block";
  public static final int MAX_PATH = 200;
  public static final int MAX_MESSAGE = 200;

  /** Onde o valor do campo entra no caminho. */
  public static final String VALUE = "{valor}";

  private static final Pattern PATH_CHARS = Pattern
      .compile("[A-Za-z0-9\\-._~!$&'()*+,;=:@/?{}]*");

  public FieldCheck {
    whenUnavailable = Names.isBlank(whenUnavailable) ? ALLOW : whenUnavailable;
  }

  public boolean hasConnection() {
    return !Names.isBlank(connectionId);
  }

  /**
   * Caminho relativo à conexão, com exatamente um {@code {valor}} ocupando um
   * segmento inteiro ou o valor inteiro de um parâmetro.
   *
   * <p>
   * INVARIANT: o caminho não troca de host nem sobe de pasta.
   */
  public boolean hasValidPath() {
    if (path == null || path.length() > MAX_PATH || !path.startsWith("/")
        || !PATH_CHARS.matcher(path).matches() || path.contains("..")) {
      return false;
    }
    if (!hasOnePlaceholder(path)) {
      return false;
    }
    String[] parts = path.split("\\?", -1);
    if (parts.length > 2 || hasEmptySegment(parts[0])) {
      return false;
    }
    return isSegment(parts[0]) || parts.length == 2 && isParameter(parts[1]);
  }

  public boolean hasValidMessage() {
    return !Names.isBlank(message) && message.length() <= MAX_MESSAGE;
  }

  public boolean hasKnownWhenUnavailable() {
    return ALLOW.equals(whenUnavailable) || BLOCK.equals(whenUnavailable);
  }

  /** Sem resposta da API, a etapa não conclui. */
  public boolean blocksWhenUnavailable() {
    return BLOCK.equals(whenUnavailable);
  }

  private static boolean hasOnePlaceholder(String path) {
    int at = path.indexOf(VALUE);
    if (at < 0) {
      return false;
    }
    String rest = path.substring(0, at) + path.substring(at + VALUE.length());
    return rest.indexOf('{') < 0 && rest.indexOf('}') < 0;
  }

  private static boolean hasEmptySegment(String route) {
    if ("/".equals(route)) {
      return false;
    }
    for (String segment : route.substring(1).split("/", -1)) {
      if (segment.isEmpty()) {
        return true;
      }
    }
    return false;
  }

  private static boolean isSegment(String route) {
    for (String segment : route.split("/")) {
      if (VALUE.equals(segment)) {
        return true;
      }
    }
    return false;
  }

  private static boolean isParameter(String query) {
    for (String parameter : query.split("&")) {
      int assign = parameter.indexOf('=');
      if (assign > 0 && VALUE.equals(parameter.substring(assign + 1))) {
        return true;
      }
    }
    return false;
  }
}
