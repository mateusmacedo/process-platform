package dev.processplatform.access.core.application.service;

/**
 * NOTE: {@code replayed} é verdadeiro quando {@code value} veio do recibo e o
 * pedido não foi executado de novo.
 */
public record Replayable<T>(T value, boolean replayed) {

  static <T> Replayable<T> executed(T value) {
    return new Replayable<>(value, false);
  }
}
