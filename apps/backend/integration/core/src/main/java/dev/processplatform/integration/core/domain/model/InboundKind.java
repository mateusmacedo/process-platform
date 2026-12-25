package dev.processplatform.integration.core.domain.model;

/**
 * O que uma mensagem de entrada faz no domínio: cria um cartão no quadro,
 * sinaliza uma execução do {@code run} ou publica no workspace um sinal ou uma
 * mensagem do processo.
 */
public enum InboundKind {
  CREATE_CARD,
  SIGNAL_RUN,
  PUBLISH_SIGNAL,
  PUBLISH_MESSAGE;

  /** A publicação de um evento do processo, que leva os valores da carga. */
  boolean carriesValues() {
    return this == PUBLISH_SIGNAL || this == PUBLISH_MESSAGE;
  }
}
