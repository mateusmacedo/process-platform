package dev.processplatform.inference.domain.model;

/**
 * O que o adaptador precisa receber de volta na volta seguinte, como o
 * raciocínio do modelo. O conteúdo é do adaptador: o laço só o devolve.
 *
 * <p>
 * INVARIANT: vive só em memória e nunca vai à tabela, à fila, ao log nem ao
 * span. O {@code toString} não mostra o conteúdo.
 */
public interface TurnContinuation {

  /** Os tokens de saída que voltam como entrada, para o teto do pedido. */
  long outputTokens();
}
