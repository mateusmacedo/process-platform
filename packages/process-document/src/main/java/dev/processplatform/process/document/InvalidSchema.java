package dev.processplatform.process.document;

/**
 * O JSON Schema trazido não pode virar uma estrutura; a mensagem, em PT-BR e
 * segura para exibir, diz o motivo. Quem converte traduz a recusa no erro da
 * própria fronteira.
 */
public final class InvalidSchema extends RuntimeException {

  private static final long serialVersionUID = 1L;

  InvalidSchema(String message) {
    super(message);
  }
}
