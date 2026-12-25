package dev.processplatform.run.core.application.service;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import dev.processplatform.run.core.domain.model.MessageDestination;
import dev.processplatform.run.core.domain.model.MessageTarget;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.MessageDestinations;
import io.smallrye.mutiny.Uni;

/** Guarda a primeira escolha de cada mensagem, como a tabela. */
public class InMemoryMessageDestinations implements MessageDestinations {

  private final Map<String, MessageDestination> settled = new ConcurrentHashMap<>();

  @Override
  public Uni<Optional<MessageDestination>> of(WorkspaceId workspace,
      String messageId) {
    return Uni.createFrom().item(() -> settledFor(messageId));
  }

  @Override
  public Uni<MessageDestination> settle(WorkspaceId workspace,
      String messageId, List<MessageTarget> chosen) {
    return Uni.createFrom().item(() -> {
      settled.putIfAbsent(messageId, MessageDestination.to(chosen));
      return settled.get(messageId);
    });
  }

  @Override
  public Uni<Void> answered(WorkspaceId workspace, String messageId,
      List<MessageTarget> accepted, List<MessageTarget> refused) {
    return Uni.createFrom()
        .item(() -> settled.compute(messageId, (id, before) -> {
          MessageDestination after = Optional.ofNullable(before)
              .orElseGet(MessageDestination::none)
              .answered(accepted, refused);
          return after.isFree() ? null : after;
        })).replaceWithVoid();
  }

  /** A escolha gravada por outra entrega. */
  public void put(String messageId, MessageTarget... chosen) {
    settled.put(messageId, MessageDestination.to(List.of(chosen)));
  }

  public Optional<MessageDestination> settledFor(String messageId) {
    return Optional.ofNullable(settled.get(messageId));
  }
}
