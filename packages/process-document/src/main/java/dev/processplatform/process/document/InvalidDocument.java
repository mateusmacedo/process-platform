package dev.processplatform.process.document;

/**
 * O documento do editor não tem o formato esperado; a mensagem, em PT-BR e
 * segura para exibir, diz o trecho ({@code graph.nodes[2].data}). Quem lê o
 * documento traduz a recusa no erro da própria fronteira.
 */
public final class InvalidDocument extends RuntimeException {

  private static final long serialVersionUID = 1L;

  InvalidDocument(String message) {
    super(message);
  }
}
