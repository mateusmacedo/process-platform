package dev.processplatform.integration.core.application.service;

import java.time.Clock;
import java.time.Instant;
import java.util.Objects;

import dev.processplatform.integration.core.IntegrationError;
import dev.processplatform.integration.core.domain.model.IdempotencyKey;
import dev.processplatform.integration.core.domain.model.IdempotencyReceipt;
import dev.processplatform.integration.core.domain.model.InboundIntegration;
import dev.processplatform.integration.core.domain.model.IntegrationId;
import dev.processplatform.integration.core.domain.model.IntegrationPermission;
import dev.processplatform.integration.core.domain.model.PersonId;
import dev.processplatform.integration.core.domain.model.RequestFingerprint;
import dev.processplatform.integration.core.domain.model.WorkspaceId;
import dev.processplatform.integration.core.domain.port.out.Grants;
import dev.processplatform.integration.core.domain.port.out.InboundIntegrations;
import dev.processplatform.integration.core.domain.port.out.MachineClients;
import dev.processplatform.integration.core.domain.port.out.Receipts;
import io.smallrye.mutiny.Uni;

/**
 * Revoga uma integração de entrada em três passos: marca a integração para
 * recusar mensagens, apaga o app client e apaga a integração com a vaga do
 * limite
 * e o recibo.
 *
 * <p>
 * WHY: se apagar o client falhar, a integração fica marcada, a entrada continua
 * recusada e a revogação pode ser repetida com a mesma revisão. A repetição não
 * remarca a integração, porque a marca já está gravada.
 */
public final class RemoveInboundIntegration {

  private static final String OPERATION = "remove-inbound-integration";

  public record Command(WorkspaceId workspace, IntegrationId integrationId,
      IdempotencyKey idempotencyKey, long expectedRevision) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(integrationId, "integrationId");
      Objects.requireNonNull(idempotencyKey, "idempotencyKey");
    }
  }

  private final Grants grants;
  private final InboundIntegrations integrations;
  private final Receipts receipts;
  private final MachineClients clients;
  private final Clock clock;

  public RemoveInboundIntegration(Grants grants,
      InboundIntegrations integrations, Receipts receipts,
      MachineClients clients, Clock clock) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.integrations = Objects.requireNonNull(integrations, "integrations");
    this.receipts = Objects.requireNonNull(receipts, "receipts");
    this.clients = Objects.requireNonNull(clients, "clients");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  public Uni<Void> execute(Command command) {
    Instant now = clock.instant();
    return grants.in(command.workspace())
        .invoke(granted -> granted.require(
            IntegrationPermission.MANAGE_WORKSPACE))
        .flatMap(granted -> {
          String fingerprint = RequestFingerprint.of(OPERATION,
              command.integrationId().value());
          return receipts.find(command.workspace(), granted.person(),
              command.idempotencyKey(), now)
              .flatMap(receipt -> receipt == null
                  ? revoke(command, granted.person(), fingerprint, now)
                  : replay(receipt, fingerprint));
        });
  }

  private Uni<Void> revoke(Command command, PersonId actor,
      String fingerprint, Instant now) {
    return integrations
        .find(command.workspace(), command.integrationId())
        .onItem().ifNull().failWith(IntegrationError::notFound)
        .flatMap(current -> {
          current.requireRevision(command.expectedRevision());
          IdempotencyReceipt receipt = IdempotencyReceipt.of(
              command.workspace(), actor, command.idempotencyKey(),
              fingerprint, command.integrationId().value(), now);
          return mark(current, command.expectedRevision())
              .flatMap(marked -> clients.delete(marked.clientId()).replaceWith(
                  marked))
              .flatMap(marked -> integrations.remove(marked, receipt));
        });
  }

  private Uni<InboundIntegration> mark(InboundIntegration current,
      long expectedRevision) {
    if (current.removalPending()) {
      return Uni.createFrom().item(current);
    }
    InboundIntegration marked = current.markedForRemoval();
    return integrations.markRemoval(marked, expectedRevision)
        .replaceWith(marked);
  }

  private Uni<Void> replay(IdempotencyReceipt receipt, String fingerprint) {
    receipt.requireSameRequest(fingerprint);
    return Uni.createFrom().voidItem();
  }
}
