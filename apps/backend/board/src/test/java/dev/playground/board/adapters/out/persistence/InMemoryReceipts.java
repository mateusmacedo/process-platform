package dev.playground.board.adapters.out.persistence;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

import dev.playground.board.core.application.service.WriteRecorder;
import dev.playground.board.core.domain.model.Actor;
import dev.playground.board.core.domain.model.CommandContext;
import dev.playground.board.core.domain.model.DomainFact;
import dev.playground.board.core.domain.model.IdempotencyKey;
import dev.playground.board.core.domain.model.WorkspaceId;
import dev.playground.board.persistence.CommandRecords;
import dev.playground.board.persistence.Outcome;
import dev.playground.board.persistence.Receipt;
import dev.playground.board.persistence.Receipts;
import io.quarkus.test.Mock;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;

/**
 * Os recibos e os fatos que os fakes em memória gravam junto da mudança, como
 * a transação do adaptador; a gravação de verdade é testada no
 * {@link CommandRecords}.
 */
@Mock
@ApplicationScoped
public class InMemoryReceipts implements Receipts, WriteRecorder {

  private final Map<String, Receipt> stored = new ConcurrentHashMap<>();
  private final List<DomainFact> facts = new CopyOnWriteArrayList<>();

  public void clear() {
    stored.clear();
    facts.clear();
  }

  public List<DomainFact> facts() {
    return List.copyOf(facts);
  }

  public void store(WorkspaceId workspace, CommandContext context,
      Outcome outcome, Object result, List<DomainFact> recorded) {
    stored.put(key(workspace, context.actor(), context.idempotencyKey()),
        new Receipt(context.requestHash(), outcome, result));
    facts.addAll(recorded);
  }

  @Override
  public void commit(WorkspaceId workspace, CommandContext context,
      Effect effect, Object result, List<DomainFact> recorded) {
    store(workspace, context, Outcome.valueOf(effect.name()), result,
        recorded);
  }

  @Override
  public Uni<Receipt> find(WorkspaceId workspace, Actor actor,
      IdempotencyKey key) {
    return Uni.createFrom().item(() -> stored.get(key(workspace, actor, key)));
  }

  private static String key(WorkspaceId workspace, Actor actor,
      IdempotencyKey key) {
    return workspace.value() + "/" + actor.value() + "/" + key.value();
  }
}
