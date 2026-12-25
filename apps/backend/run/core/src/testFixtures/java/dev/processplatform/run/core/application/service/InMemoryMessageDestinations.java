package dev.processplatform.run.core.application.service;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import dev.processplatform.run.core.domain.model.MessageTarget;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.MessageDestinations;
import io.smallrye.mutiny.Uni;

/** Guarda a primeira escolha de cada mensagem, como a tabela. */
public class InMemoryMessageDestinations implements MessageDestinations {

  private final Map<String, MessageTarget> settled = new ConcurrentHashMap<>();

  @Override
  public Uni<Optional<MessageTarget>> of(WorkspaceId workspace,
      String messageId) {
    return Uni.createFrom().item(() -> settledFor(messageId));
  }

  @Override
  public Uni<MessageTarget> settle(WorkspaceId workspace, String messageId,
      MessageTarget chosen) {
    return Uni.createFrom().item(() -> {
      settled.putIfAbsent(messageId, chosen);
      return settled.get(messageId);
    });
  }

  @Override
  public Uni<Void> release(WorkspaceId workspace, String messageId,
      MessageTarget refused) {
    return Uni.createFrom().item(() -> settled.remove(messageId, refused))
        .replaceWithVoid();
  }

  /** A escolha gravada por outra entrega. */
  public void put(String messageId, MessageTarget chosen) {
    settled.put(messageId, chosen);
  }

  public Optional<MessageTarget> settledFor(String messageId) {
    return Optional.ofNullable(settled.get(messageId));
  }
}
