package dev.processplatform.process.core.application.service;

import static dev.processplatform.process.core.application.service.Scenario.WS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Stream;

import org.junit.jupiter.api.Named;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import dev.processplatform.process.core.domain.model.ProcessId;
import dev.processplatform.process.core.domain.model.StoredVersion;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import dev.processplatform.process.core.domain.port.out.Versions;
import dev.processplatform.process.graph.domain.model.CalledProcess;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.PublishedGraphs;
import io.smallrye.mutiny.Uni;
import io.smallrye.mutiny.subscription.UniEmitter;

class CalledVersionsTest {

  private static final int CALLS = 50;

  private interface Reading {

    Uni<PublishedGraphs> read(Versions versions, WorkspaceId workspace,
        Graph graph);
  }

  /**
   * As leituras ficam pendentes até o teste as soltar ou falhar, uma a uma,
   * para contar quantas estão abertas ao mesmo tempo e quantas o join
   * cancelou.
   *
   * <p>
   * WHY: o emissor entrega o item ao join antes de chamar o onTermination, e
   * o join assina a leitura seguinte nesse intervalo; por isso a leitura sai
   * da fila e deixa de contar como aberta antes de ser completada, e só a que
   * o onTermination ainda encontra na fila foi cancelada.
   */
  private static final class HeldVersions extends InMemoryVersions {

    private final Deque<UniEmitter<? super StoredVersion>> held = new ArrayDeque<>();
    private int open;
    private int mostOpen;
    private int reads;
    private int cancelled;

    HeldVersions() {
      this(new Scenario());
    }

    private HeldVersions(Scenario scenario) {
      super(scenario.definitions, scenario.drafts, scenario.receipts,
          scenario.connections, scenario.partners);
    }

    @Override
    public Uni<StoredVersion> find(WorkspaceId workspace, ProcessId id,
        int number) {
      return Uni.createFrom().emitter(emitter -> {
        reads++;
        open++;
        mostOpen = Math.max(mostOpen, open);
        held.add(emitter);
        emitter.onTermination(() -> {
          if (held.remove(emitter)) {
            open--;
            cancelled++;
          }
        });
      });
    }

    void releaseAll() {
      while (!held.isEmpty()) {
        takeOldest().complete(null);
      }
    }

    void failOldest(Throwable failure) {
      takeOldest().fail(failure);
    }

    private UniEmitter<? super StoredVersion> takeOldest() {
      open--;
      return held.poll();
    }
  }

  static Stream<Named<Reading>> readings() {
    return Stream.<Named<Reading>>of(
        Named.of("of", CalledVersions::of),
        Named.of("ofAllLevels", CalledVersions::ofAllLevels));
  }

  private static Graph callingManyVersions() {
    List<Node> calls = new ArrayList<>();
    for (int index = 0; index < CALLS; index++) {
      CalledProcess called = new CalledProcess("p-" + index, "Pagamento", 1);
      calls.add(Node.of("sp-" + index, NodeKind.SUBPROCESS, "Chamada")
          .with(NodeField.CALLED, called));
    }
    return Graph.of(calls, List.of());
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("readings")
  void readsAtMostTheConcurrencyLimitAtATime(Reading reading) {
    HeldVersions versions = new HeldVersions();
    AtomicReference<PublishedGraphs> found = new AtomicReference<>();

    reading.read(versions, WS, callingManyVersions()).subscribe()
        .with(found::set);
    versions.releaseAll();

    assertEquals(CalledVersions.CONCURRENCY, versions.mostOpen);
    assertEquals(CALLS, versions.reads);
    assertNotNull(found.get());
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("readings")
  void stopsReadingAtTheFirstFailure(Reading reading) {
    HeldVersions versions = new HeldVersions();
    IllegalStateException boom = new IllegalStateException("boom");
    AtomicReference<PublishedGraphs> found = new AtomicReference<>();
    AtomicReference<Throwable> failure = new AtomicReference<>();

    reading.read(versions, WS, callingManyVersions()).subscribe()
        .with(found::set, failure::set);
    versions.failOldest(boom);

    assertSame(boom, failure.get());
    assertNull(found.get());
    assertEquals(CalledVersions.CONCURRENCY, versions.reads);
    assertEquals(CalledVersions.CONCURRENCY - 1, versions.cancelled);
  }
}
