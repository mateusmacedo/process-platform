package dev.processplatform.integration.core.domain.model;

/**
 * O que uma mensagem de entrada faz no domínio: cria um cartão no quadro,
 * sinaliza uma execução do {@code run} ou publica um sinal do processo no
 * workspace.
 */
public enum InboundKind {
  CREATE_CARD,
  SIGNAL_RUN,
  PUBLISH_SIGNAL
}
