package dev.processplatform.process.graph.domain.model;

import java.util.Objects;

/**
 * Ficha: marca um ponto em que a execução está parada. O id muda a cada
 * parada ({@code token-<n>}, em sequência), para que uma ação repetida sobre
 * a parada anterior seja recusada em vez de resolver a seguinte.
 */
public record RunToken(String id, String ref, State state) {

  /** Como a ficha está parada. */
  public enum State {
    /** Espera uma ação: de uma pessoa, de uma atividade, do tempo. */
    PENDING,
    /** Espera, numa junção, os outros caminhos chegarem. */
    WAITING,
    /** Marca o subprocesso em andamento; só recebe exceção. */
    SCOPE,
    /**
     * Parou num fim cujo erro nenhuma borda capturou; uma pessoa confirma o
     * fim do caminho.
     */
    FAILED
  }

  public RunToken {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(ref, "ref");
    Objects.requireNonNull(state, "state");
  }
}
