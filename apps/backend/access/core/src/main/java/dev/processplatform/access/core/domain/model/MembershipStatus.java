package dev.processplatform.access.core.domain.model;

/**
 * NOTE: {@code PENDING} é o vínculo de quem foi convidada e ainda não entrou;
 * ele passa a {@code ACTIVE} no primeiro acesso da pessoa.
 */
public enum MembershipStatus {
  ACTIVE,
  PENDING
}
