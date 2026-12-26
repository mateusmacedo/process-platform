package dev.processplatform.board.consumer.adapters.in.queue;

import java.util.Map;
import java.util.Objects;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.board.core.application.service.CreateCardForEventStart;
import dev.processplatform.board.core.application.service.CreateCardFromIntegration;
import dev.processplatform.board.core.application.service.Handling;
import dev.processplatform.board.core.domain.model.BindingKey;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.model.EventOccurrence;
import dev.processplatform.board.core.domain.model.EventStartRequest;
import dev.processplatform.board.core.domain.model.ProcessStart;
import dev.processplatform.board.core.domain.model.RunId;
import dev.processplatform.board.core.domain.model.RunStartPoint;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;

/**
 * As mensagens que criam um cartão: a do formulário de uma integração e a da
 * ocorrência de um Início por evento.
 *
 * <p>
 * SAFETY: a mensagem fora do esquema falha dizendo só o campo, e nunca o valor
 * dele, porque a falha vai para o log e o {@code start.values} traz os dados
 * do evento.
 */
@ApplicationScoped
public class CardCreations {

  private static final ObjectMapper JSON = new ObjectMapper();
  private static final TypeReference<Map<String, Object>> VALUES = new TypeReference<>() {
  };

  private final CreateCardFromIntegration createFromIntegration;
  private final CreateCardForEventStart createForEventStart;

  public CardCreations(CreateCardFromIntegration createFromIntegration,
      CreateCardForEventStart createForEventStart) {
    this.createFromIntegration = Objects.requireNonNull(createFromIntegration,
        "createFromIntegration");
    this.createForEventStart = Objects.requireNonNull(createForEventStart,
        "createForEventStart");
  }

  /**
   * WHY: o corpo de outro workspace é recusa, e não falha: a mensagem é
   * reconhecida e não volta para a fila.
   */
  public Uni<Handling> fromIntegration(InboxMessage message) {
    if (!message.workspaceId().equals(message.text("workspaceId"))) {
      return Uni.createFrom().item(new Handling(Handling.Kind.REFUSED,
          "workspace_mismatch"));
    }
    return Uni.createFrom()
        .item(() -> new CreateCardFromIntegration.Command(
            new WorkspaceId(message.workspaceId()),
            new BoardId(InboxCommands.required(message, "boardId")),
            new ColumnId(InboxCommands.required(message, "columnId")),
            InboxCommands.required(message, "integrationId"),
            InboxCommands.required(message, "senderKey"),
            InboxCommands.required(message, "title"),
            message.text("description"),
            message.correlationId()))
        .flatMap(createFromIntegration::execute);
  }

  public Uni<Handling> forEventStart(InboxMessage message) {
    return Uni.createFrom()
        .item(() -> new CreateCardForEventStart.Command(
            InboxCommands.deliveryOf(message), requestOf(message),
            message.chainDepth(), message.automationId()))
        .flatMap(createForEventStart::execute);
  }

  private static EventStartRequest requestOf(InboxMessage message) {
    return new EventStartRequest(
        new BoardId(InboxCommands.required(message, "boardId")),
        new BindingKey(InboxCommands.required(message, "bindingKey")),
        InboxCommands.version(message, "bindingVersion"),
        new RunId(InboxCommands.required(message, "runId")),
        InboxCommands.required(message, "title"),
        new EventOccurrence(InboxCommands.required(message, "occurrenceId"),
            startOf(message.body().path("start"))));
  }

  private static RunStartPoint startOf(JsonNode start) {
    ProcessStart.Kind kind = ProcessStart.Kind
        .of(start.path("kind").asText(""))
        .filter(found -> found != ProcessStart.Kind.NONE)
        .orElseThrow(() -> new InboxCommands.MalformedMessage(
            "o corpo não tem start.kind de um evento"));
    JsonNode values = start.path("values");
    if (!values.isObject()) {
      throw new InboxCommands.MalformedMessage(
          "o corpo não tem start.values");
    }
    return RunStartPoint.byEvent(filled(start, "nodeId"), kind,
        filled(start, "definitionId"), JSON.convertValue(values, VALUES));
  }

  private static String filled(JsonNode start, String field) {
    String value = start.path(field).asText("");
    if (value.isBlank()) {
      throw new InboxCommands.MalformedMessage(
          "o corpo não tem start." + field);
    }
    return value;
  }
}
