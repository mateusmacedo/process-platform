package dev.processplatform.run.worker.adapters.in.engine;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * A atividade do reconciliador nos testes do workflow: guarda as janelas que
 * recebe e responde a contagem dada.
 */
class FakeReconciler implements ReconcilerActivities {

  private final List<ReconcileWindow> windows = new CopyOnWriteArrayList<>();
  private volatile ReconcileReport report = new ReconcileReport(0, 0);

  void answer(ReconcileReport next) {
    report = next;
  }

  List<ReconcileWindow> windows() {
    return List.copyOf(windows);
  }

  @Override
  public ReconcileReport reconcileClosed(ReconcileWindow window) {
    windows.add(window);
    return report;
  }
}
