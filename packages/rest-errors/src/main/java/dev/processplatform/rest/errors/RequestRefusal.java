package dev.processplatform.rest.errors;

import java.util.Map;
import java.util.Objects;

/**
 * Um pedido que a API respondeu com erro: o código do corpo, o status e o modelo
 * da rota, sem o valor do caminho nem a mensagem.
 */
public record RequestRefusal(String code, int status, String route) {

  public RequestRefusal {
    Objects.requireNonNull(code, "code");
    Objects.requireNonNull(route, "route");
  }

  /** A recusa como propriedades de uma medida. */
  public Map<String, String> properties() {
    return Map.of("code", code, "status", String.valueOf(status), "route",
        route);
  }
}
