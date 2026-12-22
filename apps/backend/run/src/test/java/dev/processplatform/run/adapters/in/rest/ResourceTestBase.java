package dev.processplatform.run.adapters.in.rest;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.eclipse.microprofile.rest.client.inject.RestClient;
import org.junit.jupiter.api.BeforeEach;

import dev.processplatform.run.adapters.out.persistence.InMemoryReceipts;
import dev.processplatform.run.adapters.out.persistence.InMemoryRunTimeline;
import dev.processplatform.run.adapters.out.persistence.InMemoryRuns;
import dev.processplatform.run.adapters.out.rest.AccessClient;
import dev.processplatform.run.core.domain.model.Actor;
import dev.processplatform.run.core.domain.model.Authorship;
import dev.processplatform.run.core.domain.model.BindingRef;
import dev.processplatform.run.core.domain.model.BoardId;
import dev.processplatform.run.core.domain.model.CardId;
import dev.processplatform.run.core.domain.model.IdempotencyKey;
import dev.processplatform.run.core.domain.model.PersonId;
import dev.processplatform.run.core.domain.model.ProcessRef;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.PublishedVersion;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.StartRequest;
import dev.processplatform.run.core.domain.model.Trigger;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import io.quarkus.test.InjectMock;
import io.smallrye.mutiny.Uni;
import jakarta.inject.Inject;

/**
 * O que os testes das rotas dividem: a pessoa logada, as permissões que o
 * {@code access} responde, as execuções guardadas e os fakes em memória,
 * esvaziados a cada teste.
 */
abstract class ResourceTestBase {

  static final String RUNS = "/v1/workspaces/w-1/runs";
  static final WorkspaceId WORKSPACE = new WorkspaceId("w-1");
  static final ProcessRef PROCESS = new ProcessRef("p-buy", 2);
  static final List<String> ALL = List.of("executions:read",
      "executions:manage");
  static final Instant STARTED = Instant.parse("2026-12-10T12:00:00Z");

  @InjectMock
  @RestClient
  AccessClient access;

  @Inject
  InMemoryRuns runs;

  @Inject
  InMemoryReceipts receipts;

  @Inject
  InMemoryRunTimeline timeline;

  @BeforeEach
  void startEmpty() {
    runs.clear();
    receipts.clear();
    timeline.clear();
    grant(ALL);
  }

  void grant(List<String> permissions) {
    when(access.me(anyString())).thenReturn(Uni.createFrom()
        .item(new AccessClient.Me("p-ana", List.of(
            new AccessClient.JoinedWorkspace("w-1", permissions)))));
  }

  /** A execução ativa do cartão, iniciada minutos depois da base. */
  ProcessRun store(String run, String card, long minutesAfter) {
    ProcessRun started = ProcessRun.start(
        new StartRequest(WORKSPACE, new RunId(run), new CardId(card),
            new BoardId("b-1"), new BindingRef("k-buy", 3), PROCESS,
            List.of("approved"), Trigger.COLUMN, Optional.empty()),
        Optional.of(new PublishedVersion(PROCESS, "Compras", true)),
        new Authorship(WORKSPACE, Actor.of(new PersonId("p-bruno")),
            new IdempotencyKey("evt-" + run),
            STARTED.plusSeconds(minutesAfter * 60)))
        .state();
    runs.put(WORKSPACE, started);
    return started;
  }
}
