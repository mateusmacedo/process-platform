package dev.processplatform.run.worker.adapters.in.engine;

import dev.processplatform.run.core.domain.model.AppliedDelivery;

/** A entrada da atividade que procura uma entrega no arquivo (ADR 0029). */
public record DeliveryLookup(String workspaceId, String runId,
    AppliedDelivery.Kind kind, String id, String correlationId)
    implements
      CorrelatedInput {
}
