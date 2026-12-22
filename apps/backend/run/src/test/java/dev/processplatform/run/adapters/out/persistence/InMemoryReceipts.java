package dev.processplatform.run.adapters.out.persistence;

import java.util.HashMap;
import java.util.Map;

import dev.processplatform.run.core.domain.model.Actor;
import dev.processplatform.run.core.domain.model.IdempotencyKey;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.persistence.Receipt;
import dev.processplatform.run.persistence.Receipts;
import io.quarkus.test.Mock;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;

/**
 * O fake dos recibos como bean dos testes do Quarkus: um recibo por
 * workspace, autor, chave e execução, como a tabela guarda.
 */
@Mock
@ApplicationScoped
public class InMemoryReceipts implements Receipts {

  private final Map<String, Receipt> stored = new HashMap<>();

  public void store(WorkspaceId workspace, Actor actor, IdempotencyKey key,
      RunId run, Receipt receipt) {
    stored.put(keyOf(workspace, actor, key, run), receipt);
  }

  public void clear() {
    stored.clear();
  }

  @Override
  public Uni<Receipt> find(WorkspaceId workspace, Actor actor,
      IdempotencyKey key, RunId run) {
    return Uni.createFrom()
        .item(() -> stored.get(keyOf(workspace, actor, key, run)));
  }

  private static String keyOf(WorkspaceId workspace, Actor actor,
      IdempotencyKey key, RunId run) {
    return workspace.value() + "#" + actor.value() + "#" + key.value() + "#"
        + run.value();
  }
}
