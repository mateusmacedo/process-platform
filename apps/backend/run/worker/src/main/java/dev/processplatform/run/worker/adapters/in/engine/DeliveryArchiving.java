package dev.processplatform.run.worker.adapters.in.engine;

import java.util.List;

import dev.processplatform.run.core.domain.model.AppliedDelivery;

/** A entrada da atividade que arquiva as entregas aplicadas (ADR 0029). */
public record DeliveryArchiving(String workspaceId, String runId,
    List<AppliedDelivery> deliveries, String correlationId)
    implements
      CorrelatedInput {

  public DeliveryArchiving {
    deliveries = List.copyOf(deliveries);
  }
}
