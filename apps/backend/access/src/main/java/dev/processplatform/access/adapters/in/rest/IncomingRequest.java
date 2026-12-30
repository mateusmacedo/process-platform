package dev.processplatform.access.adapters.in.rest;

import java.util.Map;

import jakarta.enterprise.context.RequestScoped;

import dev.processplatform.idempotency.RequestHash;

/**
 * O pedido em curso, como chegou: o método, o caminho e o corpo, para o hash da
 * chave de repetição, e as chaves de log da rota, para as linhas que saem fora
 * da thread do pedido.
 */
@RequestScoped
public class IncomingRequest {

  private String method = "";
  private String path = "";
  private Map<String, String> route = Map.of();
  private byte[] body = new byte[0];

  void start(String receivedMethod, String receivedPath,
      Map<String, String> routeFields) {
    this.method = receivedMethod;
    this.path = receivedPath;
    this.route = routeFields;
  }

  void body(byte[] received) {
    this.body = received.clone();
  }

  Map<String, String> route() {
    return route;
  }

  String hash() {
    return RequestHash.of(method, path, body);
  }
}
