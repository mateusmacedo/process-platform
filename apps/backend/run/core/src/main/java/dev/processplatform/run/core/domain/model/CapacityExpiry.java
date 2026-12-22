package dev.processplatform.run.core.domain.model;

/**
 * O vencimento da espera por vaga que o {@code board} publicou
 * ({@code card.capacity-wait-expired.v1}, ADR 0042 e ADR 0043): o marco que
 * esperava e a coluna cheia.
 */
public record CapacityExpiry(String milestone, String columnId) {

  public CapacityExpiry {
    Texts.require(milestone, "a chave do marco");
    Texts.require(columnId, "a coluna do marco");
  }
}
