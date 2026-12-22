package dev.processplatform.task.adapters.out.persistence;

import java.util.HashMap;
import java.util.Map;

import dev.processplatform.task.core.domain.model.Actor;
import dev.processplatform.task.core.domain.model.IdempotencyKey;
import dev.processplatform.task.core.domain.model.TaskId;
import dev.processplatform.task.core.domain.model.WorkspaceId;
import dev.processplatform.task.persistence.Receipt;
import dev.processplatform.task.persistence.Receipts;
import io.quarkus.test.Mock;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;

/**
 * O fake dos recibos como bean dos testes do Quarkus: um recibo por
 * workspace, autor, chave e tarefa, como a tabela guarda.
 */
@Mock
@ApplicationScoped
public class InMemoryReceipts implements Receipts {

  private final Map<String, Receipt> stored = new HashMap<>();

  public void store(WorkspaceId workspace, Actor actor, IdempotencyKey key,
      TaskId task, Receipt receipt) {
    stored.put(keyOf(workspace, actor, key, task), receipt);
  }

  public void clear() {
    stored.clear();
  }

  @Override
  public Uni<Receipt> find(WorkspaceId workspace, Actor actor,
      IdempotencyKey key, TaskId task) {
    return Uni.createFrom()
        .item(() -> stored.get(keyOf(workspace, actor, key, task)));
  }

  private static String keyOf(WorkspaceId workspace, Actor actor,
      IdempotencyKey key, TaskId task) {
    return workspace.value() + "#" + actor.value() + "#" + key.value() + "#"
        + task.value();
  }
}
