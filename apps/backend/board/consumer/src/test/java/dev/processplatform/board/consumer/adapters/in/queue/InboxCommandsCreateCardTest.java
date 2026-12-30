package dev.processplatform.board.consumer.adapters.in.queue;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import dev.processplatform.board.consumer.AutomationRunsStub;
import dev.processplatform.board.consumer.ShutDownStub;
import dev.processplatform.board.core.application.service.ApplyMilestone;
import dev.processplatform.board.core.application.service.CloseCardRun;
import dev.processplatform.board.core.application.service.CreateCardForEventStart;
import dev.processplatform.board.core.application.service.CreateCardFromIntegration;
import dev.processplatform.board.core.application.service.FinishDelegatedCard;
import dev.processplatform.board.core.application.service.Handling;
import dev.processplatform.board.core.application.service.ReleaseDelegatedSteps;
import io.smallrye.mutiny.Uni;

class InboxCommandsCreateCardTest {

  private static final ObjectMapper JSON = new ObjectMapper();
  private static final Duration PATIENCE = Duration.ofSeconds(5);
  private static final Handling DONE = new Handling(Handling.Kind.APPLIED,
      "ok");

  private final CreateCardFromIntegration createCard = mock(
      CreateCardFromIntegration.class);
  private final InboxCommands inbox = new InboxCommands(
      mock(ApplyMilestone.class), mock(CloseCardRun.class),
      mock(ReleaseDelegatedSteps.class), mock(FinishDelegatedCard.class),
      AutomationRunsStub.none(), new CardCreations(createCard,
          mock(CreateCardForEventStart.class)),
      null, ShutDownStub.none());

  @BeforeEach
  void wireTheUseCase() {
    when(createCard.execute(any())).thenReturn(Uni.createFrom().item(DONE));
  }

  @Test
  void createsTheCardWithTheIntegrationFieldsOfTheBody() {
    Handling handling = apply(message("w-legal", body()));

    ArgumentCaptor<CreateCardFromIntegration.Command> command = ArgumentCaptor
        .forClass(CreateCardFromIntegration.Command.class);
    verify(createCard).execute(command.capture());
    assertEquals(DONE, handling);
    assertEquals("w-legal", command.getValue().workspace().value());
    assertEquals("b-compras", command.getValue().board().value());
    assertEquals("c-todo", command.getValue().column().value());
    assertEquals("int-1", command.getValue().integrationId());
    assertEquals("pedido-1", command.getValue().senderKey());
    assertEquals("Novo contato", command.getValue().title());
    assertEquals("Site", command.getValue().description());
    assertEquals("correlation-1", command.getValue().correlationId());
  }

  @Test
  void passesAnAbsentDescriptionAsBlank() {
    ObjectNode body = body();
    body.remove("description");

    apply(message("w-legal", body));

    ArgumentCaptor<CreateCardFromIntegration.Command> command = ArgumentCaptor
        .forClass(CreateCardFromIntegration.Command.class);
    verify(createCard).execute(command.capture());
    assertEquals("", command.getValue().description());
  }

  @Test
  void refusesAMessageWhoseBodyNamesAnotherWorkspace() {
    Handling handling = apply(message("w-outro", body()));

    assertEquals(Handling.Kind.REFUSED, handling.kind());
    assertEquals("workspace_mismatch", handling.detail());
    verify(createCard, never()).execute(any());
  }

  @Test
  void failsAMessageWithoutTheBoardSoItGoesToTheRetryPath() {
    ObjectNode body = body();
    body.remove("boardId");

    var inbound = message("w-legal", body);
    assertThrows(RuntimeException.class, () -> apply(inbound));
    verify(createCard, never()).execute(any());
  }

  private static ObjectNode body() {
    ObjectNode body = JSON.createObjectNode();
    body.put("workspaceId", "w-legal");
    body.put("integrationId", "int-1");
    body.put("integrationName", "Formulário do site");
    body.put("senderKey", "pedido-1");
    body.put("boardId", "b-compras");
    body.put("columnId", "c-todo");
    body.put("title", "Novo contato");
    body.put("description", "Site");
    return body;
  }

  private static InboxMessage message(String envelopeWorkspace,
      ObjectNode body) {
    return new InboxMessage("msg-1", InboxCommands.CARD_CREATE_REQUESTED,
        "evt-1", envelopeWorkspace, "correlation-1", body);
  }

  private Handling apply(InboxMessage message) {
    return inbox.apply(message).await().atMost(PATIENCE);
  }
}
