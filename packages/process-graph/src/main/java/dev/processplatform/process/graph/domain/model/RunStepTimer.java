package dev.processplatform.process.graph.domain.model;

import java.util.Objects;

/**
 * O relógio da própria etapa que espera um tempo no meio do fluxo: a etapa, a
 * ficha da ativação e o tempo já calculado. Fica no estado enquanto a ficha
 * está parada ali ({@link RunState#stepTimers}).
 *
 * <p>
 * WHY: o tempo é calculado uma vez, na chegada da ficha. Os dados que outro
 * caminho muda depois não deslocam a espera, e quem executa a versão tem o
 * mesmo vencimento depois do recomeço do histórico.
 */
public record RunStepTimer(String step, String token, RunTimer timer) {

  public RunStepTimer {
    Objects.requireNonNull(step, "step");
    Objects.requireNonNull(token, "token");
    Objects.requireNonNull(timer, "timer");
  }

  boolean isOf(RunToken held) {
    return token.equals(held.id()) && step.equals(held.ref());
  }

  /** O relógio da mesma ativação, com outro tempo. */
  RunStepTimer with(RunTimer other) {
    return new RunStepTimer(step, token, other);
  }
}
