package dev.processplatform.integration.core.domain.model;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import dev.processplatform.integration.core.IntegrationError;
import dev.processplatform.integration.core.IntegrationError.FieldRefusal;

/**
 * O destino de uma inscrição, conferido só na forma: esquema, host, credenciais
 * e porta (ADR 0048). A checagem de IP fica na entrega, depois da resolução do
 * nome.
 *
 * <p>
 * WHY: a forma é conferida ao salvar para o cliente corrigir logo; o IP, só na
 * entrega, porque o nome pode mudar de endereço depois de salvo.
 */
public record WebhookUrl(String value) {

  static final int MAX_LENGTH = 2048;
  private static final Set<Integer> ALLOWED_PORTS = Set.of(-1, 80, 443);
  private static final String FIELD = "url";

  public static WebhookUrl parse(String raw, boolean plainHttpAllowed) {
    String refusal = refusalOf(raw, plainHttpAllowed);
    if (refusal != null) {
      throw IntegrationError
          .invalidDestination(List.of(new FieldRefusal(FIELD, refusal)));
    }
    return new WebhookUrl(raw);
  }

  private static String refusalOf(String raw, boolean plainHttpAllowed) {
    if (raw == null || raw.isBlank()) {
      return "Informe a URL do destino.";
    }
    if (raw.length() > MAX_LENGTH) {
      return "A URL tem no máximo " + MAX_LENGTH + " caracteres.";
    }
    URI uri;
    try {
      uri = new URI(raw);
    } catch (URISyntaxException invalid) {
      return "A URL não é válida.";
    }
    String schemeRefusal = schemeRefusal(uri, plainHttpAllowed);
    if (schemeRefusal != null) {
      return schemeRefusal;
    }
    if (uri.getHost() == null || uri.getHost().isBlank()) {
      return "A URL precisa ter um host.";
    }
    if (uri.getRawUserInfo() != null) {
      return "A URL não pode ter credenciais.";
    }
    if (!allowedPort(uri.getPort(), plainHttpAllowed)) {
      return "A porta da URL precisa ser 80 ou 443, ou ficar vazia.";
    }
    return null;
  }

  /**
   * WHY: no ambiente local, o receptor de teste escuta em porta livre; a mesma
   * chave que libera o http local libera a porta. Fora dele, vale só 80, 443 ou
   * vazia, como no guard de entrega.
   */
  private static boolean allowedPort(int port, boolean plainHttpAllowed) {
    if (ALLOWED_PORTS.contains(port)) {
      return true;
    }
    return plainHttpAllowed && port > 0 && port <= 65535;
  }

  private static String schemeRefusal(URI uri, boolean plainHttpAllowed) {
    String scheme = uri.getScheme() == null
        ? ""
        : uri.getScheme().toLowerCase(Locale.ROOT);
    if ("https".equals(scheme)) {
      return null;
    }
    if ("http".equals(scheme) && plainHttpAllowed) {
      return null;
    }
    if ("http".equals(scheme)) {
      return "Só o ambiente local aceita http; use https.";
    }
    return "A URL precisa usar https.";
  }
}
