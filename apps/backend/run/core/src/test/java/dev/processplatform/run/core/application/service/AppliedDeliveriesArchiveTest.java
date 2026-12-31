package dev.processplatform.run.core.application.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.run.core.domain.model.AppliedDelivery;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.WorkspaceId;

/** Arquivar as entregas aplicadas e procurá-las depois. */
class AppliedDeliveriesArchiveTest {

  private static final WorkspaceId WORKSPACE = new WorkspaceId("w-1");
  private static final RunId RUN = new RunId("r-1");
  private static final AppliedDelivery SENT = new AppliedDelivery(
      AppliedDelivery.Kind.REQUEST, "e-1", null);

  @Test
  void findsWhatWasArchivedByKindAndId() {
    InMemoryAppliedDeliveries applied = new InMemoryAppliedDeliveries();
    new ArchiveAppliedDeliveries(applied).execute(
        new ArchiveAppliedDeliveries.Command(WORKSPACE, RUN, List.of(SENT)))
        .await().indefinitely();
    FindAppliedDelivery find = new FindAppliedDelivery(applied);

    assertEquals(Optional.of(SENT),
        find.execute(new FindAppliedDelivery.Query(WORKSPACE, RUN,
            AppliedDelivery.Kind.REQUEST, "e-1")).await().indefinitely());
    assertEquals(Optional.empty(),
        find.execute(new FindAppliedDelivery.Query(WORKSPACE, RUN,
            AppliedDelivery.Kind.MILESTONE_ANSWER, "e-1")).await()
            .indefinitely());
  }
}
