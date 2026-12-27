package dev.processplatform.process.adapters.out.contract;

import java.util.List;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * A autenticação de um pedido do Postman.
 *
 * <p>
 * WHY: a chave, o token e a senha ficam gravados ao lado do tipo; daqui só saem
 * o tipo e o nome do cabeçalho.
 */
record PostmanAuth(JsonNode auth) {

  private static final String KEY = "apikey";

  void read(ConnectionAuth onConnection, OperationNotices notices) {
    String type = auth.path("type").asText("");
    if (type.isEmpty() || "noauth".equals(type)) {
      return;
    }
    if ("bearer".equals(type)) {
      onConnection.askForToken();
    } else if ("basic".equals(type)) {
      onConnection.askForPassword();
    } else if (isKeyInHeader(type)) {
      onConnection.askForKey(keyAttribute("key"));
    } else {
      ConnectionAuth.tellNotCovered(List.of(type), notices);
    }
  }

  /** NOTE: sem dizer o lugar, o Postman manda a chave num cabeçalho. */
  private boolean isKeyInHeader(String type) {
    return KEY.equals(type) && !"query".equals(keyAttribute("in"))
        && !keyAttribute("key").isBlank();
  }

  /** Na versão 2.0 os atributos são um objeto; na 2.1, uma lista. */
  private String keyAttribute(String name) {
    JsonNode attributes = auth.path(KEY);
    if (attributes.isObject()) {
      return attributes.path(name).asText("");
    }
    for (JsonNode attribute : attributes) {
      if (name.equals(attribute.path("key").asText(""))) {
        return attribute.path("value").asText("");
      }
    }
    return "";
  }
}
