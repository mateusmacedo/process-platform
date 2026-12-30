package dev.processplatform.access.core.domain.port.out;

import dev.processplatform.access.core.domain.model.PersonId;
import dev.processplatform.access.core.domain.model.RecentWorkspaceList;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import dev.processplatform.idempotency.NewReceipt;
import io.smallrye.mutiny.Uni;

/** Os últimos workspaces de cada pessoa. */
public interface RecentWorkspaces {

  Uni<RecentWorkspaceList> of(PersonId person);

  /**
   * Põe o workspace na frente da lista da pessoa e grava o recibo junto, sem
   * perder o que outro pedido da mesma pessoa gravou ao mesmo tempo.
   */
  Uni<Void> open(PersonId person, WorkspaceId workspace, NewReceipt receipt);
}
