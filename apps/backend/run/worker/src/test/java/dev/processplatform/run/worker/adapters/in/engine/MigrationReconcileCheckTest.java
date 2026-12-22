package dev.processplatform.run.worker.adapters.in.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;

import dev.processplatform.run.core.application.service.ReconcileMigrations;
import io.smallrye.mutiny.Uni;

class MigrationReconcileCheckTest {

  @Test
  void aRoundReportsWhatItCheckedAdvancedAndFailed() {
    ReconcileMigrations reconcile = mock(ReconcileMigrations.class);
    when(reconcile.execute()).thenReturn(Uni.createFrom()
        .item(new ReconcileMigrations.Report(3, 2, 1)));

    assertEquals(new MigrationRound(3, 2, 1),
        new MigrationReconcileCheck(reconcile).reconcileOpen());
  }

  @Test
  void aRoundWithoutFailuresReportsNoFailure() {
    ReconcileMigrations reconcile = mock(ReconcileMigrations.class);
    when(reconcile.execute()).thenReturn(Uni.createFrom()
        .item(new ReconcileMigrations.Report(0, 0, 0)));

    assertEquals(new MigrationRound(0, 0, 0),
        new MigrationReconcileCheck(reconcile).reconcileOpen());
  }
}
