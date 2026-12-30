package dev.processplatform.rest.errors;

/**
 * Conta os pedidos que não puderam ser respondidos porque o {@code access} não
 * deu as permissões.
 *
 * <p>
 * WHY: porta, como o {@link RefusalCounter}: a lib não conhece quem escreve as
 * medidas do serviço. Sem um bean deste tipo, sobra a linha do log.
 */
@FunctionalInterface
public interface AccessFailureCounter {

  void countUnavailable(String reason);
}
