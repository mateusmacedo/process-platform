package dev.processplatform.process.core.domain.model;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;

import dev.processplatform.process.core.ProcessError;
import dev.processplatform.process.graph.domain.model.Names;

/**
 * O que quem administra o workspace configura numa conexão (ADR 0044): nome
 * único no workspace (até 80 caracteres), tipo, destino (o endereço HTTP, ou o
 * endereço que recebe as respostas do e-mail), capacidade de chamadas
 * simultâneas (1 a 100), limite de chamadas por minuto (1 a 600), só no HTTP,
 * os nomes dos cabeçalhos de idempotência e de autenticação e, só no e-mail,
 * os domínios de destinatário permitidos.
 *
 * <p>
 * NOTE: os cabeçalhos faltam ({@code null}) quando não configurados. O destino
 * HTTP é conferido só na forma: a porta e o esquema exigidos fora do ambiente
 * local são da {@link DestinationPolicy}, e a recusa de faixas privadas,
 * depois da resolução do nome, é do worker que faz a chamada. O e-mail sai
 * sempre com o remetente da plataforma, que não é configurado aqui.
 */
public record ConnectionSettings(String name, ConnectionType type,
    String destination, int capacity, String idempotencyHeader,
    String authHeader, int ratePerMinute,
    RecipientDomains allowedRecipientDomains) {

  public static final int DEFAULT_CAPACITY = 5;
  public static final int DEFAULT_RATE_PER_MINUTE = 60;
  static final int MAX_NAME_LENGTH = 80;
  static final int MAX_CAPACITY = 100;
  static final int MAX_RATE_PER_MINUTE = 600;
  private static final int MAX_DESTINATION_LENGTH = 2048;
  private static final int MAX_EMAIL_LENGTH = 254;
  private static final Pattern HEADER_NAME = Pattern
      .compile("^[!#$%&'*+.^_`|~0-9A-Za-z-]{1,100}$");

  public ConnectionSettings {
    Objects.requireNonNull(type, "type");
    Objects.requireNonNull(allowedRecipientDomains, "allowedRecipientDomains");
    name = requireName(name);
    destination = requireDestination(type, destination);
    requireCapacity(capacity);
    idempotencyHeader = optionalHeader(type, idempotencyHeader,
        "de idempotência");
    authHeader = optionalHeader(type, authHeader, "de autenticação");
    requireDistinctHeaders(idempotencyHeader, authHeader);
    requireRatePerMinute(ratePerMinute);
    requireRecipientDomainsOnEmail(type, allowedRecipientDomains);
  }

  /** O nome sem espaços nas pontas e sem diferença de maiúsculas. */
  public String nameKey() {
    return Names.key(name);
  }

  /**
   * O destino fala com o mesmo servidor (esquema, nome e porta) que o de
   * {@code other}; no e-mail, sempre.
   */
  public boolean sameOrigin(ConnectionSettings other) {
    if (type != ConnectionType.HTTP) {
      return true;
    }
    return HttpOrigin.of(destination)
        .equals(HttpOrigin.of(other.destination()));
  }

  private static String requireName(String name) {
    if (Names.isBlank(name)) {
      throw ProcessError.invalidInput("Informe o nome da conexão.");
    }
    String trimmed = Names.trim(name);
    if (trimmed.length() > MAX_NAME_LENGTH) {
      throw ProcessError.invalidInput("O nome da conexão tem no máximo "
          + MAX_NAME_LENGTH + " caracteres.");
    }
    return trimmed;
  }

  private static String requireDestination(ConnectionType type,
      String destination) {
    if (destination == null || destination.isBlank()) {
      throw ProcessError.invalidInput("Informe o destino da conexão.");
    }
    String trimmed = destination.strip();
    if (type == ConnectionType.HTTP) {
      requireHttpAddress(trimmed);
    } else {
      requireEmailAddress(trimmed);
    }
    return trimmed;
  }

  private static void requireHttpAddress(String destination) {
    if (destination.length() > MAX_DESTINATION_LENGTH || !isHttpAddress(
        destination)) {
      throw ProcessError.invalidDestination("O destino da conexão HTTP é um "
          + "endereço http:// ou https:// com o nome do servidor, sem "
          + "usuário, consulta nem fragmento.");
    }
  }

  private static boolean isHttpAddress(String destination) {
    URI address = parsed(destination);
    if (address == null) {
      return false;
    }
    return isWebScheme(address.getScheme()) && address.getHost() != null
        && hasOnlyHostAndPath(address);
  }

  /** O endereço, ou {@code null} quando o texto não é um URI. */
  private static URI parsed(String destination) {
    try {
      return new URI(destination);
    } catch (URISyntaxException malformed) {
      return null;
    }
  }

  private static boolean isWebScheme(String scheme) {
    if (scheme == null) {
      return false;
    }
    String lower = scheme.toLowerCase(Locale.ROOT);
    return "http".equals(lower) || "https".equals(lower);
  }

  private static boolean hasOnlyHostAndPath(URI address) {
    return address.getRawUserInfo() == null && address.getRawQuery() == null
        && address.getRawFragment() == null;
  }

  private static void requireEmailAddress(String destination) {
    if (destination.length() > MAX_EMAIL_LENGTH
        || !isEmailAddress(destination)) {
      throw ProcessError.invalidDestination("O destino da conexão de e-mail "
          + "é o endereço que recebe as respostas das mensagens.");
    }
  }

  private static boolean isEmailAddress(String address) {
    int at = address.indexOf('@');
    if (at <= 0 || at != address.lastIndexOf('@')) {
      return false;
    }
    return !containsWhitespace(address)
        && hasDottedLabels(address.substring(at + 1));
  }

  private static boolean hasDottedLabels(String domain) {
    String[] labels = domain.split("\\.", -1);
    if (labels.length < 2) {
      return false;
    }
    for (String label : labels) {
      if (label.isEmpty()) {
        return false;
      }
    }
    return true;
  }

  private static boolean containsWhitespace(String text) {
    for (int index = 0; index < text.length(); index++) {
      if (Character.isWhitespace(text.charAt(index))) {
        return true;
      }
    }
    return false;
  }

  private static void requireCapacity(int capacity) {
    if (capacity < 1 || capacity > MAX_CAPACITY) {
      throw ProcessError.invalidInput("A capacidade da conexão vai de 1 a "
          + MAX_CAPACITY + " chamadas simultâneas.");
    }
  }

  private static void requireRatePerMinute(int ratePerMinute) {
    if (ratePerMinute < 1 || ratePerMinute > MAX_RATE_PER_MINUTE) {
      throw ProcessError.invalidInput("O limite da conexão vai de 1 a "
          + MAX_RATE_PER_MINUTE + " chamadas por minuto.");
    }
  }

  private static void requireRecipientDomainsOnEmail(ConnectionType type,
      RecipientDomains domains) {
    if (type != ConnectionType.EMAIL && !domains.isEmpty()) {
      throw ProcessError.invalidInput("Os domínios de destinatário só valem "
          + "para conexões de e-mail.");
    }
  }

  private static String optionalHeader(ConnectionType type, String header,
      String purpose) {
    if (header == null) {
      return null;
    }
    if (type != ConnectionType.HTTP) {
      throw ProcessError.invalidInput("O cabeçalho " + purpose
          + " só vale para conexões HTTP.");
    }
    if (!HEADER_NAME.matcher(header).matches()) {
      throw ProcessError.invalidInput("O cabeçalho " + purpose
          + " precisa ser um nome de cabeçalho HTTP válido.");
    }
    return header;
  }

  private static void requireDistinctHeaders(String idempotencyHeader,
      String authHeader) {
    if (idempotencyHeader != null
        && idempotencyHeader.equalsIgnoreCase(authHeader)) {
      throw ProcessError.invalidInput("Os cabeçalhos de idempotência e de "
          + "autenticação precisam ser diferentes.");
    }
  }
}
