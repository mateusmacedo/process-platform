package dev.processplatform.board.core.domain.model;

/**
 * Como a coluna de destino recebe o cartão: dentro do limite, como qualquer
 * movimento de pessoa e de política ({@code WITHIN_LIMIT}), ou acima dele,
 * como o movimento pedido pelo marco de uma execução cujo vínculo passa do
 * limite na coluna cheia ({@code BEYOND_LIMIT}).
 */
public enum WipAdmission {
  WITHIN_LIMIT,
  BEYOND_LIMIT
}
