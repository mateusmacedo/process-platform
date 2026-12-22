package dev.processplatform.run.worker.adapters.in.engine;

import io.temporal.activity.ActivityInterface;

/** A atividade do reconciliador de migrações: avança os registros parados. */
@ActivityInterface
public interface MigrationReconcileActivities {

  MigrationRound reconcileOpen();
}
