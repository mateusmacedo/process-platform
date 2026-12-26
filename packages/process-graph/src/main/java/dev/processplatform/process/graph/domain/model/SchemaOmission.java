package dev.processplatform.process.graph.domain.model;

import java.util.Objects;

/**
 * Um ponto do JSON Schema trazido que não coube na estrutura.
 *
 * @param code
 *          o motivo, estável para quem lê a resposta
 * @param path
 *          o campo, como {@code itens[].preco}; vazio na raiz do arquivo
 * @param message
 *          o motivo em PT-BR, pronto para exibir
 */
public record SchemaOmission(String code, String path, String message) {

  public SchemaOmission {
    Objects.requireNonNull(code, "code");
    Objects.requireNonNull(path, "path");
    Objects.requireNonNull(message, "message");
  }
}
