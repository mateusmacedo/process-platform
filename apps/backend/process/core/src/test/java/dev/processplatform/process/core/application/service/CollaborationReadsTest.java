package dev.processplatform.process.core.application.service;

import static dev.processplatform.process.core.application.service.Scenario.WS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.core.domain.model.CollaborationReferences;
import dev.processplatform.process.core.domain.model.Partner;
import dev.processplatform.process.core.domain.model.PartnerId;
import dev.processplatform.process.core.domain.model.ProcessId;
import dev.processplatform.process.core.domain.model.StoredVersion;
import dev.processplatform.process.core.domain.model.TestCollaborations;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Participant;
import io.smallrye.mutiny.Uni;

class CollaborationReadsTest {

  /**
   * As leituras ficam pendentes até o teste as soltar, uma a uma, para contar
   * quantas estão abertas ao mesmo tempo.
   */
  private static final class Held {

    private final Deque<Runnable> pending = new ArrayDeque<>();
    private int open;
    private int mostOpen;
    private int reads;

    private <T> Uni<T> missing() {
      return Uni.createFrom().emitter(emitter -> {
        reads++;
        open++;
        mostOpen = Math.max(mostOpen, open);
        pending.add(() -> {
          open--;
          emitter.complete(null);
        });
      });
    }

    private void releaseAll() {
      while (!pending.isEmpty()) {
        pending.poll().run();
      }
    }
  }

  private final Scenario scenario = new Scenario();
  private final Held held = new Held();
  private final InMemoryPartners heldPartners = new InMemoryPartners() {
    @Override
    public Uni<Partner> find(WorkspaceId workspace, PartnerId id) {
      return held.missing();
    }
  };
  private final InMemoryVersions heldVersions = new InMemoryVersions(
      scenario.definitions, scenario.drafts, scenario.receipts,
      scenario.connections, scenario.partners) {
    @Override
    public Uni<StoredVersion> find(WorkspaceId workspace, ProcessId id,
        int number) {
      return held.missing();
    }
  };

  private void reads(Graph graph, int expected) {
    AtomicReference<CollaborationReferences> found = new AtomicReference<>();

    CollaborationReads.of(heldPartners, heldVersions, WS, graph).subscribe()
        .with(found::set);
    held.releaseAll();

    assertEquals(CollaborationReads.CONCURRENCY, held.mostOpen);
    assertEquals(expected, held.reads);
    assertNotNull(found.get());
  }

  @Test
  void readsNothingWithoutACollaboration() {
    CollaborationReferences read = CollaborationReads
        .of(heldPartners, heldVersions, WS, Graphs.valid()).await()
        .indefinitely();

    assertSame(CollaborationReferences.none(), read);
    assertEquals(0, held.reads);
  }

  @Test
  void readsAtMostTheLimitOfPartnersAtATime() {
    List<String> companies = new ArrayList<>();
    for (int index = 0; index < 50; index++) {
      companies.add("pe-" + index);
    }

    reads(TestCollaborations.declaring(Graphs.valid(),
        List.of(TestCollaborations.supplier().withPartners(companies,
            List.of("pe-0")))),
        50);
  }

  @Test
  void readsAtMostTheLimitOfVersionsAtATime() {
    List<Participant> participants = new ArrayList<>();
    for (int index = 0; index < 50; index++) {
      participants.add(TestCollaborations.using("p-" + index,
          "process-" + index, 1));
    }
    participants.add(TestCollaborations.using("p-repetido", "process-0", 1));

    reads(TestCollaborations.declaring(Graphs.valid(), participants), 50);
  }
}
