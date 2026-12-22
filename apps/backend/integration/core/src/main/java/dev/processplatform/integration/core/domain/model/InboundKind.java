package dev.processplatform.integration.core.domain.model;

/**
 * O que uma mensagem de entrada faz no domínio: cria um cartão no quadro ou
 * sinaliza uma execução do {@code run}.
 */
public enum InboundKind {
  CREATE_CARD,
  SIGNAL_RUN
}
