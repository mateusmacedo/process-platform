package dev.processplatform.process.adapters.out.persistence;

import dev.processplatform.process.core.domain.model.Partner;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import io.quarkus.test.Mock;
import io.smallrye.mutiny.Uni;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * O fake dos parceiros como bean dos testes do Quarkus, no lugar do adaptador;
 * a gravação de verdade é testada no adaptador.
 *
 * <p>
 * NOTE: {@code Singleton}, porque o fake do núcleo não tem escopo normal.
 */
@Mock
@Singleton
public class InMemoryPartners
    extends
      dev.processplatform.process.core.application.service.InMemoryPartners {

  private final AtomicBoolean unreadable = new AtomicBoolean();

  /**
   * O banco falha só na próxima lista: o access fora tem resposta própria, e a
   * falha não vaza para outro teste.
   */
  public void failNextList() {
    unreadable.set(true);
  }

  @Override
  public Uni<List<Partner>> list(WorkspaceId workspace) {
    return unreadable.getAndSet(false)
        ? Uni.createFrom()
            .failure(new IllegalStateException("falha do banco"))
        : super.list(workspace);
  }

  @Inject
  void keepReceipts(InMemoryReceipts receipts) {
    recordIn(receipts);
  }
}
