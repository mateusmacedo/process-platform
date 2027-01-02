package dev.processplatform.run.worker.adapters.in.engine;

import dev.processplatform.run.core.application.service.ArchiveAppliedDeliveries;
import dev.processplatform.run.core.application.service.DeliverRetainedMessages.Outcome;
import dev.processplatform.run.core.application.service.FindAppliedDelivery;
import dev.processplatform.run.core.domain.model.AppliedDelivery;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;

/**
 * As entregas de uma execução fora da memória do motor: as mensagens guardadas
 * antes da espera e o arquivo das já aplicadas (ADR 0029).
 */
@ApplicationScoped
public class RunDeliveries {

  private final RetainedDeliveries retained;
  private final ArchiveAppliedDeliveries archiveApplied;
  private final FindAppliedDelivery findApplied;

  public RunDeliveries(RetainedDeliveries retained,
      ArchiveAppliedDeliveries archiveApplied,
      FindAppliedDelivery findApplied) {
    this.retained = retained;
    this.archiveApplied = archiveApplied;
    this.findApplied = findApplied;
  }

  Uni<Outcome> deliverRetained(RetainedLookup lookup) {
    return retained.deliver(lookup);
  }

  Uni<Void> archive(DeliveryArchiving archiving) {
    return archiveApplied.execute(new ArchiveAppliedDeliveries.Command(
        new WorkspaceId(archiving.workspaceId()),
        new RunId(archiving.runId()), archiving.deliveries()));
  }

  /** A entrega arquivada, ou {@code null} quando o arquivo não a tem. */
  Uni<AppliedDelivery> find(DeliveryLookup lookup) {
    return findApplied
        .execute(new FindAppliedDelivery.Query(
            new WorkspaceId(lookup.workspaceId()), new RunId(lookup.runId()),
            lookup.kind(), lookup.id()))
        .map(found -> found.orElse(null));
  }
}
