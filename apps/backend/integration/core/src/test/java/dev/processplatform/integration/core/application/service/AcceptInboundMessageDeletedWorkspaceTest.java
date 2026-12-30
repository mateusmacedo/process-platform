package dev.processplatform.integration.core.application.service;

import static dev.processplatform.integration.core.application.service.Scenario.ACTOR;
import static dev.processplatform.integration.core.application.service.Scenario.CLOCK;
import static dev.processplatform.integration.core.application.service.Scenario.NOW;
import static dev.processplatform.integration.core.application.service.Scenario.WORKSPACE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.integration.core.IntegrationError;
import dev.processplatform.integration.core.domain.model.InboundAcceptance;
import dev.processplatform.integration.core.domain.model.InboundDefinition;
import dev.processplatform.integration.core.domain.model.InboundIntegration;
import dev.processplatform.integration.core.domain.model.InboundKind;
import dev.processplatform.integration.core.domain.model.IntegrationId;
import dev.processplatform.integration.core.domain.model.WorkspaceClosure;
import io.smallrye.mutiny.Uni;

class AcceptInboundMessageDeletedWorkspaceTest {

  private static final IntegrationId INTEGRATION = new IntegrationId("int-1");
  private static final String CLIENT = "client-1";

  private final InMemoryInboundIntegrations integrations = new InMemoryInboundIntegrations();
  private final InMemoryInboundReceptions receptions = new InMemoryInboundReceptions();
  private final InMemoryInboundAcceptances acceptances = new InMemoryInboundAcceptances();
  private final InMemoryWorkspaceClosures closures = new InMemoryWorkspaceClosures();
  private final StubWorkspaceStatus status = new StubWorkspaceStatus();
  private AcceptInboundMessage accept;

  @BeforeEach
  void setUp() {
    integrations.seed(InboundIntegration.create(INTEGRATION, WORKSPACE,
        InboundDefinition.of("Formulário do site", InboundKind.CREATE_CARD,
            "board-1", "column-1", true),
        CLIENT, ACTOR, NOW));
    accept = new AcceptInboundMessage(
        new FindActiveInboundClient(integrations), receptions, acceptances,
        CLOCK, new DeletedWorkspaces(closures, status));
  }

  private IntegrationError refusal() {
    Uni<InboundAcceptance> accepting = accept
        .execute(new AcceptInboundMessage.Command(WORKSPACE, INTEGRATION,
            CLIENT, "order-1", "req-1", Map.of("title", "Novo contato")));
    return assertThrows(IntegrationError.class, () -> await(accepting));
  }

  private void assertSameAnswerAsARefusedCredential(IntegrationError refusal) {
    IntegrationError refusedCredential = IntegrationError
        .inboundMessageRefused();
    assertEquals(IntegrationError.Code.WORKSPACE_DELETED, refusal.code());
    assertEquals(refusedCredential.code().value(), refusal.code().value());
    assertEquals(refusedCredential.getMessage(), refusal.getMessage());
    assertEquals(0, acceptances.written().size());
  }

  @Test
  void refusesAMessageForAWorkspaceMarkedAsDeleted() {
    closures.markClosed(new WorkspaceClosure(WORKSPACE, ACTOR, "evt-1", NOW))
        .await().indefinitely();

    assertSameAnswerAsARefusedCredential(refusal());
  }

  /**
   * WHY: o consumo da exclusão desliga a integração e apaga a credencial, e quem
   * ainda tem um token continua a receber a recusa de workspace excluído.
   */
  @Test
  void refusesAsDeletedAfterTheShutdownDisabledTheIntegration() {
    closures.markClosed(new WorkspaceClosure(WORKSPACE, ACTOR, "evt-1", NOW))
        .await().indefinitely();
    integrations.seed(InboundIntegration.create(INTEGRATION, WORKSPACE,
        InboundDefinition.of("Formulário do site", InboundKind.CREATE_CARD,
            "board-1", "column-1", true),
        CLIENT, ACTOR, NOW).withCredentialErased(NOW).disabled(ACTOR, NOW));

    assertSameAnswerAsARefusedCredential(refusal());
  }

  @Test
  void refusesAMessageForAWorkspaceTheAccessSaysIsDeleted() {
    status.deleted();

    assertSameAnswerAsARefusedCredential(refusal());
  }

  @Test
  void refusesAsUnavailableWithoutAcceptingWhenTheStatusIsNotAnswered() {
    status.unavailable();

    IntegrationError refusal = refusal();

    assertEquals(IntegrationError.Code.WORKSPACE_STATUS_UNAVAILABLE,
        refusal.code());
    assertEquals(0, acceptances.written().size());
  }

  private static <T> T await(Uni<T> pending) {
    return pending.await().indefinitely();
  }
}
