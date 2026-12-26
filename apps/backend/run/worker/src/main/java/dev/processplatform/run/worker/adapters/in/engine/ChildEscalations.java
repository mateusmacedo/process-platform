package dev.processplatform.run.worker.adapters.in.engine;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * As escalações entre a execução filha e a mãe: as que esta execução entrega
 * à mãe, na ordem do lançamento, e até qual de cada filha ela já recebeu,
 * pelo sinal ou pelo resultado da filha.
 */
final class ChildEscalations {

  private final List<RunView.EscalationView> thrown = new ArrayList<>();
  private final Map<String, Integer> received = new LinkedHashMap<>();
  private int sent;

  void raise(RunView.EscalationView escalation) {
    thrown.add(escalation);
  }

  List<RunView.EscalationView> thrown() {
    return List.copyOf(thrown);
  }

  /**
   * Repõe as escalações lançadas no histórico anterior, que a mãe já recebeu
   * lá. NOTE: até onde cada filha mandou não vem, porque nenhuma está aberta.
   */
  void restore(List<RunView.EscalationView> carried) {
    thrown.addAll(carried);
    sent = thrown.size();
  }

  /** As escalações ainda não mandadas, que passam a contar como mandadas. */
  List<ChildEscalation> takeUnsent(String childRunId) {
    List<ChildEscalation> unsent = after(childRunId, thrown, sent);
    sent = thrown.size();
    return unsent;
  }

  /** Se a escalação do sinal é nova; a repetida não é aplicada de novo. */
  boolean accept(ChildEscalation escalation) {
    if (escalation.sequence() <= receivedFrom(escalation.childRunId())) {
      return false;
    }
    received.put(escalation.childRunId(), escalation.sequence());
    return true;
  }

  /**
   * As escalações do resultado da filha que o sinal não trouxe, que passam a
   * contar como recebidas.
   */
  List<ChildEscalation> missing(String childRunId,
      List<RunView.EscalationView> all) {
    List<ChildEscalation> missing = after(childRunId, all,
        receivedFrom(childRunId));
    received.put(childRunId, Math.max(all.size(), receivedFrom(childRunId)));
    return missing;
  }

  private int receivedFrom(String childRunId) {
    return received.getOrDefault(childRunId, 0);
  }

  private static List<ChildEscalation> after(String childRunId,
      List<RunView.EscalationView> all, int count) {
    List<ChildEscalation> rest = new ArrayList<>();
    for (int index = count; index < all.size(); index++) {
      rest.add(new ChildEscalation(childRunId, index + 1, all.get(index)));
    }
    return rest;
  }
}
