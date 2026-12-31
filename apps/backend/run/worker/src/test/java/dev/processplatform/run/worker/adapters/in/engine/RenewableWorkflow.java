package dev.processplatform.run.worker.adapters.in.engine;

import dev.processplatform.run.core.domain.model.SignalBroadcast;

/**
 * O interpretador que recomeça o histórico quando o teste manda, por um sinal
 * difundido que ninguém escuta, em vez de esperar o histórico crescer até a
 * sugestão do servidor.
 *
 * <p>
 * NOTE: o sinal está no histórico, e por isso o replay chega à mesma escolha.
 * No histórico seguinte, a sugestão volta a faltar.
 */
public class RenewableWorkflow extends InterpreterWorkflow {

  /** O servidor sugere o recomeço. */
  static final String RENEW = "recomecar-historico";

  /** O servidor sugere o recomeço, e o histórico está perto do limite. */
  static final String NEARLY_FULL = "historico-no-limite";

  private boolean suggested;
  private boolean nearlyFull;

  @Override
  public void signalBroadcast(SignalBroadcast broadcast) {
    boolean full = NEARLY_FULL.equals(broadcast.signalName());
    nearlyFull = nearlyFull || full;
    suggested = suggested || full || RENEW.equals(broadcast.signalName());
    super.signalBroadcast(broadcast);
  }

  @Override
  boolean renewalSuggested() {
    return suggested;
  }

  @Override
  boolean historyNearlyFull() {
    return nearlyFull;
  }
}
