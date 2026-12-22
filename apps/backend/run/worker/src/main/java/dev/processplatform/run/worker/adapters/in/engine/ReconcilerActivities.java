package dev.processplatform.run.worker.adapters.in.engine;

import io.temporal.activity.ActivityInterface;

/** A atividade do reconciliador: confere a janela e corrige a projeção. */
@ActivityInterface
public interface ReconcilerActivities {

  ReconcileReport reconcileClosed(ReconcileWindow window);
}
