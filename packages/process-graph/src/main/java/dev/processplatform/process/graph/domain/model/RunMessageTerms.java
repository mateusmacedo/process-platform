package dev.processplatform.process.graph.domain.model;

import java.util.List;
import java.util.Objects;

/**
 * O que a versão declara para uma mensagem, além da carga: o prazo em que ela
 * fica guardada ({@link MessageRetention}, {@code null} sem um) e as chaves de
 * correlação que ela leva.
 */
public record RunMessageTerms(String message, String retention,
    List<RunCorrelationKey> keys) {

  public RunMessageTerms {
    Objects.requireNonNull(message, "message");
    keys = List.copyOf(keys);
  }
}
