package dev.processplatform.assistance.core.domain.port.out;

import java.util.List;

import dev.processplatform.assistance.core.domain.model.CatalogActivity;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/**
 * Lê no serviço de processos as atividades que uma tarefa automatizada pode
 * executar, com a permissão da pessoa do pedido (ADR 0024).
 */
@FunctionalInterface
public interface ActivityCatalog {

  Uni<List<CatalogActivity>> in(WorkspaceId workspace);
}
