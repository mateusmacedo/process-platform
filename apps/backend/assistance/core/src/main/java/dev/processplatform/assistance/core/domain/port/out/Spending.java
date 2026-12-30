package dev.processplatform.assistance.core.domain.port.out;

import java.time.Instant;

import dev.processplatform.assistance.core.domain.model.MonthlySpend;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/** Lê o que cada workspace compromete com o modelo, por mês. */
public interface Spending {

  /**
   * O comprometido do mês em que {@code at} cai, com o teto do espaço. Inclui o
   * reservado em {@link SpendReservations} e ainda não trocado pelo real.
   */
  Uni<MonthlySpend> of(WorkspaceId workspace, Instant at);
}
