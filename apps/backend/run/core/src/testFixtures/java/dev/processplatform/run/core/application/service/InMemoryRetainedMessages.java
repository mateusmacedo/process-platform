package dev.processplatform.run.core.application.service;

import java.time.Instant;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import dev.processplatform.run.core.domain.model.RetainedMessage;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.RetainedMessages;
import io.smallrye.mutiny.Uni;

/** As mensagens guardadas em memória, com as mesmas regras da tabela. */
public class InMemoryRetainedMessages implements RetainedMessages {

  private final Map<String, RetainedMessage> held = Collections
      .synchronizedMap(new LinkedHashMap<>());

  @Override
  public Uni<RetainedMessage> hold(RetainedMessage message) {
    return Uni.createFrom().item(() -> {
      held.putIfAbsent(message.messageId(), message);
      return held.get(message.messageId());
    });
  }

  @Override
  public Uni<List<RetainedMessage>> named(WorkspaceId workspace,
      String messageName) {
    return Uni.createFrom().item(() -> all().stream()
        .filter(message -> message.workspace().equals(workspace)
            && message.messageName().equals(messageName))
        .sorted(Comparator.comparing(RetainedMessage::arrivedAt)).toList());
  }

  @Override
  public Uni<Boolean> remove(WorkspaceId workspace, String messageName,
      String messageId) {
    return Uni.createFrom().item(() -> held.remove(messageId) != null);
  }

  @Override
  public Uni<List<RetainedMessage>> expired(Instant now) {
    return Uni.createFrom().item(() -> all().stream()
        .filter(message -> !message.expiresAt().isAfter(now))
        .sorted(Comparator.comparing(RetainedMessage::expiresAt)).toList());
  }

  public void put(RetainedMessage message) {
    held.put(message.messageId(), message);
  }

  public List<RetainedMessage> all() {
    return List.copyOf(held.values());
  }
}
