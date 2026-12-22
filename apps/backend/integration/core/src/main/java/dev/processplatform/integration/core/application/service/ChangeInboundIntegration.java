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
import dev.processplatform.integration.core.domain.port.out.Receipts;
import io.smallrye.mutiny.Uni;

/**
 * Troca o nome e o ligada/desligada de uma integração de entrada, com a revisão
 * esperada. O tipo e o alvo não mudam.
 */
public final class ChangeInboundIntegration {

  private static final String OPERATION = "change-inbound-integration";

  public record Command(WorkspaceId workspace, IntegrationId integrationId,
      IdempotencyKey idempotencyKey, String name, Boolean enabled,
      long expectedRevision) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(integrationId, "integrationId");
      Objects.requireNonNull(idempotencyKey, "idempotencyKey");
    }
  }

  private final Grants grants;
  private final InboundIntegrations integrations;
  private final Receipts receipts;
  private final Clock clock;

  public ChangeInboundIntegration(Grants grants,
      InboundIntegrations integrations, Receipts receipts, Clock clock) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.integrations = Objects.requireNonNull(integrations, "integrations");
    this.receipts = Objects.requireNonNull(receipts, "receipts");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  public Uni<InboundIntegration> execute(Command command) {
    Instant now = clock.instant();
    return grants.in(command.workspace())
        .invoke(granted -> granted.require(
            IntegrationPermission.MANAGE_WORKSPACE))
        .flatMap(granted -> {
          String fingerprint = RequestFingerprint.of(OPERATION,
              command.integrationId().value(), String.valueOf(command.name()),
              String.valueOf(command.enabled()),
              Long.toString(command.expectedRevision()));
          return receipts.find(command.workspace(), granted.person(),
              command.idempotencyKey(), now)
              .flatMap(receipt -> receipt == null
                  ? change(command, granted.person(), fingerprint, now)
                  : replay(receipt, fingerprint));
        });
  }

  private Uni<InboundIntegration> change(Command command, PersonId actor,
      String fingerprint, Instant now) {
    return integrations
        .find(command.workspace(), command.integrationId())
        .onItem().ifNull().failWith(IntegrationError::notFound)
        .flatMap(current -> {
          InboundIntegration changed = current.change(
              current.definition().withNameAndEnabled(command.name(),
                  command.enabled()),
              actor, now, command.expectedRevision());
          IdempotencyReceipt receipt = IdempotencyReceipt.of(
              command.workspace(), actor, command.idempotencyKey(),
              fingerprint, command.integrationId().value(), now);
          return integrations
              .change(changed, command.expectedRevision(), receipt)
              .replaceWith(changed);
        });
  }

  private Uni<InboundIntegration> replay(IdempotencyReceipt receipt,
      String fingerprint) {
    receipt.requireSameRequest(fingerprint);
    return integrations
        .find(receipt.workspace(), new IntegrationId(receipt.resultId()))
        .onItem().ifNull().failWith(IntegrationError::notFound);
  }
}
