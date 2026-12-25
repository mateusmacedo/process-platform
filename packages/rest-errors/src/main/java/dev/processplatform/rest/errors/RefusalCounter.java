package dev.processplatform.rest.errors;

/**
 * Conta os pedidos que a API respondeu com erro, por código.
 *
 * <p>
 * WHY: porta, e não a medida pronta: a lib não conhece quem escreve as medidas
 * do serviço. A API que quer a medida publica um bean deste tipo; sem ele, o
 * código sai só na linha do pedido.
 */
@FunctionalInterface
public interface RefusalCounter {

  void count(RequestRefusal refusal);
}
