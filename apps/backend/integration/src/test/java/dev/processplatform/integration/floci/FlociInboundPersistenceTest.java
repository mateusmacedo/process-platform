package dev.processplatform.integration.floci;

import static dev.processplatform.integration.core.application.service.Scenario.ACTOR;
import static dev.processplatform.integration.core.support.TestAwait.awaitResult;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import org.awaitility.Awaitility;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import dev.processplatform.integration.core.IntegrationError;
import dev.processplatform.integration.core.domain.model.IdempotencyKey;
import dev.processplatform.integration.core.domain.model.IdempotencyReceipt;
import dev.processplatform.integration.core.domain.model.InboundDefinition;
import dev.processplatform.integration.core.domain.model.InboundIntegration;
import dev.processplatform.integration.core.domain.model.InboundKind;
import dev.processplatform.integration.core.domain.model.InboundReception;
import dev.processplatform.integration.core.domain.model.IntegrationId;
import dev.processplatform.integration.core.domain.model.ReceptionPage;
import dev.processplatform.integration.core.domain.model.WorkspaceId;
import dev.processplatform.integration.persistence.DynamoInboundIntegrations;
import dev.processplatform.integration.persistence.DynamoInboundReceptions;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.TestProfile;
import io.smallrye.mutiny.Uni;
import jakarta.inject.Inject;

/**
 * As integrações de entrada e as recepções contra a tabela do Floci. Cada teste
 * grava num workspace único da execução; a limpeza apaga só as integrações
 * desse workspace, que o próprio teste criou.
 */
@QuarkusTest
@Tag("floci")
@TestProfile(FlociIntegrationProfile.class)
class FlociInboundPersistenceTest {

  private static final int LIMIT = InboundIntegration.MAX_PER_WORKSPACE;
  private static final Duration POLL_TIMEOUT = Duration.ofSeconds(10);
  private static final Duration POLL_INTERVAL = Duration.ofMillis(250);

  @Inject
  DynamoInboundIntegrations integrations;

  @Inject
  DynamoInboundReceptions receptions;

  private final String run = UUID.randomUUID().toString();
  private final WorkspaceId workspace = new WorkspaceId("floci-" + run);
  private final Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);

  @AfterEach
  void removeWhatThisRunCreated() {
    for (InboundIntegration left : integrations.listIn(workspace)
        .await().indefinitely()) {
      integrations.markRemoval(left, left.revision()).await().indefinitely();
      integrations.remove(left, receipt("cleanup-" + left.id().value()))
          .await().indefinitely();
    }
  }

  @Test
  void anIntegrationRoundTripsAndIsFoundByItsClient() {
    InboundIntegration created = integration(1);

    integrations.add(created, receipt("add-1")).await().indefinitely();

    assertEquals(created, integrations.find(workspace, created.id())
        .await().indefinitely());
    assertEquals(List.of(created), integrations.listIn(workspace)
        .await().indefinitely());
    assertEquals(created, byClient(created.clientId()));
  }

  @Test
  void theWorkspaceRefusesTheIntegrationAfterTheLimit() {
    for (int i = 1; i <= LIMIT; i++) {
      integrations.add(integration(i), receipt("add-" + i))
          .await().indefinitely();
    }

    Uni<?> pending = integrations.add(integration(LIMIT + 1),
        receipt("add-" + (LIMIT + 1)));
    IntegrationError error = assertThrows(IntegrationError.class,
        () -> awaitResult(pending));

    assertEquals(IntegrationError.Code.INBOUND_INTEGRATION_LIMIT_REACHED,
        error.code());
  }

  @Test
  void aChangeHoldsTheRevisionAndAStaleOneIsRefused() {
    InboundIntegration created = integration(1);
    integrations.add(created, receipt("add-1")).await().indefinitely();
    InboundIntegration renamed = created.change(
        created.definition().withNameAndEnabled("Renomeada", false),
        ACTOR, now, 1);

    integrations.change(renamed, 1, receipt("change-1"))
        .await().indefinitely();

    Uni<?> pending = integrations.change(renamed, 1, receipt("change-2"));
    IntegrationError stale = assertThrows(IntegrationError.class,
        () -> awaitResult(pending));
    assertEquals(IntegrationError.Code.PRECONDITION_FAILED, stale.code());
    assertEquals(2, integrations.find(workspace, created.id())
        .await().indefinitely().revision());
  }

  @Test
  void removalFreesTheSlotAndTheIntegrationIsGone() {
    InboundIntegration created = integration(1);
    integrations.add(created, receipt("add-1")).await().indefinitely();
    integrations.markRemoval(created, 1).await().indefinitely();

    integrations.remove(created, receipt("remove-1")).await().indefinitely();

    assertNull(integrations.find(workspace, created.id())
        .await().indefinitely());
    assertEquals(List.of(), integrations.listIn(workspace)
        .await().indefinitely());
    assertNull(integrations.findByClientId(created.clientId())
        .await().indefinitely());
  }

  @Test
  void receptionsAreReadNewestFirstInPages() {
    IntegrationId id = new IntegrationId("int-rec");
    for (int i = 0; i < 3; i++) {
      receptions.save(workspace, id, new InboundReception(
          now.plusMillis(i), "sender", InboundReception.Outcome.ACCEPTED,
          null)).await().indefinitely();
    }

    ReceptionPage first = receptions.latest(workspace, id, 2, null)
        .await().indefinitely();
    assertEquals(2, first.items().size());
    assertEquals(now.plusMillis(2), first.items().get(0).receivedAt());
    assertNotNull(first.nextCursor());

    ReceptionPage second = receptions.latest(workspace, id, 2,
        first.nextCursor()).await().indefinitely();
    assertEquals(List.of(now), second.items().stream()
        .map(InboundReception::receivedAt).toList());
    assertNull(second.nextCursor());
  }

  @Test
  void fiveReceptionsReadInPagesOfTwoWithTheCursorUntilTheLastPage() {
    IntegrationId id = new IntegrationId("int-pages");
    for (int i = 0; i < 5; i++) {
      receptions.save(workspace, id, new InboundReception(
          now.plusMillis(i), "sender-" + i, InboundReception.Outcome.ACCEPTED,
          null)).await().indefinitely();
    }

    ReceptionPage first = receptions.latest(workspace, id, 2, null)
        .await().indefinitely();
    ReceptionPage second = receptions.latest(workspace, id, 2,
        first.nextCursor()).await().indefinitely();
    ReceptionPage last = receptions.latest(workspace, id, 2,
        second.nextCursor()).await().indefinitely();

    assertEquals(List.of(now.plusMillis(4), now.plusMillis(3)),
        instants(first));
    assertEquals(List.of(now.plusMillis(2), now.plusMillis(1)),
        instants(second));
    assertEquals(List.of(now), instants(last));
    assertNotNull(first.nextCursor());
    assertNotNull(second.nextCursor());
    assertNull(last.nextCursor());
  }

  private static List<Instant> instants(ReceptionPage page) {
    return page.items().stream().map(InboundReception::receivedAt).toList();
  }

  @Test
  void aDisabledOrMarkedIntegrationIsSeenAtOnceByItsClient() {
    InboundIntegration created = integration(1);
    integrations.add(created, receipt("add-1")).await().indefinitely();
    assertEquals(created, byClient(created.clientId()));

    InboundIntegration disabled = created.change(
        created.definition().withNameAndEnabled("Entrada 1", false),
        ACTOR, now, 1);
    integrations.change(disabled, 1, receipt("change-1"))
        .await().indefinitely();
    assertFalse(integrations.findByClientId(created.clientId())
        .await().indefinitely().acceptsMessages());

    integrations.markRemoval(disabled, 2).await().indefinitely();
    InboundIntegration marked = integrations.findByClientId(created.clientId())
        .await().indefinitely();
    assertTrue(marked.removalPending());
    assertFalse(marked.acceptsMessages());
  }

  private InboundIntegration integration(int number) {
    return InboundIntegration.create(new IntegrationId("int-" + number),
        workspace, InboundDefinition.of("Entrada " + number,
            InboundKind.SIGNAL_RUN, null, null, true),
        "client-" + run + "-" + number, ACTOR, now);
  }

  private IdempotencyReceipt receipt(String key) {
    return IdempotencyReceipt.of(workspace, ACTOR,
        new IdempotencyKey(key + "-" + run.substring(0, 8)), "fingerprint",
        key, now);
  }

  /** NOTE: o índice gsi2 é eventualmente consistente; a espera é limitada. */
  private InboundIntegration byClient(String clientId) {
    AtomicReference<InboundIntegration> found = new AtomicReference<>();
    Awaitility.await().atMost(POLL_TIMEOUT).pollInterval(POLL_INTERVAL)
        .until(() -> {
          found.set(integrations.findByClientId(clientId).await()
              .indefinitely());
          return found.get() != null;
        });
    return found.get();
  }

}
