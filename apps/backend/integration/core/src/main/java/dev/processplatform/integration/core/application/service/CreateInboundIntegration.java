package dev.processplatform.integration.core.application.service;

import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.function.Supplier;

import dev.processplatform.integration.core.IntegrationError;
import dev.processplatform.integration.core.domain.model.IdempotencyKey;
import dev.processplatform.integration.core.domain.model.IdempotencyReceipt;
import dev.processplatform.integration.core.domain.model.InboundDefinition;
import dev.processplatform.integration.core.domain.model.InboundIntegration;
import dev.processplatform.integration.core.domain.model.InboundKind;
import dev.processplatform.integration.core.domain.model.IntegrationId;
import dev.processplatform.integration.core.domain.model.IntegrationPermission;
import dev.processplatform.integration.core.domain.model.MachineClient;
import dev.processplatform.integration.core.domain.model.PersonId;
import dev.processplatform.integration.core.domain.model.WorkspaceGrants;
import dev.processplatform.integration.core.domain.model.WorkspaceId;
import dev.processplatform.integration.core.domain.port.out.Grants;
import dev.processplatform.integration.core.domain.port.out.InboundIntegrations;
import dev.processplatform.integration.core.domain.port.out.MachineClients;
import dev.processplatform.integration.core.domain.port.out.OrphanedMachineClients;
import dev.processplatform.integration.core.domain.port.out.Receipts;
import io.smallrye.mutiny.Uni;

/**
 * Cria uma integração de entrada e o app client dela. O segredo do client sai
 * na
 * resposta uma vez; a repetição com a mesma {@code Idempotency-Key} devolve a
 * integração sem ele.
 *
 * <p>
 * WHY: a ordem é verificar o limite, criar o client, gravar a integração e o
 * recibo juntos e, se a gravação falhar, apagar o client. Assim nunca existe
 * integração apontando para client inexistente. O resíduo possível é um client
 * órfão quando o próprio apagamento falha; a integração não o referencia, e o
 * erro original é o que volta para quem pediu.
 */
public final class CreateInboundIntegration {

  private static final String OPERATION = "create-inbound-integration";

  /** A integração nova; {@code clientSecret} é nulo quando é repetição. */
  public record Created(InboundIntegration integration, String clientSecret) {

    @Override
    public String toString() {
      return "Created[integration=" + integration
          + ", clientSecret=redacted]";
    }
  }

  public record Command(WorkspaceId workspace, IdempotencyKey idempotencyKey,
      String name, InboundKind kind, String boardId, String columnId,
      Boolean enabled) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(idempotencyKey, "idempotencyKey");
    }
  }

  /**
   * A emissão do client de máquina de uma integração: quem o cria e apaga, o
   * escopo que ele recebe e o aviso do que ficou órfão.
   */
  public record ClientProvisioning(MachineClients clients, String ingestScope,
      OrphanedMachineClients orphans) {

    public ClientProvisioning {
      Objects.requireNonNull(clients, "clients");
      Objects.requireNonNull(ingestScope, "ingestScope");
      Objects.requireNonNull(orphans, "orphans");
    }

    public ClientProvisioning(MachineClients clients, String ingestScope) {
      this(clients, ingestScope, (workspace, clientId, cause) -> {
      });
    }
  }

  private final Grants grants;
  private final InboundIntegrations integrations;
  private final Receipts receipts;
  private final MachineClients clients;
  private final Clock clock;
  private final Supplier<IntegrationId> newId;
  private final String ingestScope;
  private final OrphanedMachineClients orphans;

  public CreateInboundIntegration(Grants grants,
      InboundIntegrations integrations, Receipts receipts,
      ClientProvisioning provisioning, Clock clock,
      Supplier<IntegrationId> newId) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.integrations = Objects.requireNonNull(integrations, "integrations");
    this.receipts = Objects.requireNonNull(receipts, "receipts");
    Objects.requireNonNull(provisioning, "provisioning");
    this.clients = provisioning.clients();
    this.ingestScope = provisioning.ingestScope();
    this.orphans = provisioning.orphans();
    this.clock = Objects.requireNonNull(clock, "clock");
    this.newId = Objects.requireNonNull(newId, "newId");
  }

  public Uni<Created> execute(Command command) {
    Instant now = clock.instant();
    return grants.in(command.workspace())
        .invoke(granted -> granted.require(
            IntegrationPermission.MANAGE_WORKSPACE))
        .flatMap(granted -> {
          InboundDefinition definition = InboundDefinition.of(command.name(),
              command.kind(), command.boardId(), command.columnId(),
              command.enabled());
          String fingerprint = definition.fingerprint(OPERATION, "");
          return receipts.find(command.workspace(), granted.person(),
              command.idempotencyKey(), now)
              .flatMap(receipt -> receipt == null
                  ? create(granted, command, definition, fingerprint, now)
                  : replay(receipt, fingerprint));
        });
  }

  private Uni<Created> create(WorkspaceGrants granted, Command command,
      InboundDefinition definition, String fingerprint, Instant now) {
    IntegrationId id = newId.get();
    PersonId actor = granted.person();
    IdempotencyReceipt receipt = IdempotencyReceipt.of(command.workspace(),
        actor, command.idempotencyKey(), fingerprint, id.value(), now);
    return ensureRoom(command.workspace())
        .flatMap(ignored -> clients.create(definition.name(), ingestScope))
        .flatMap(client -> {
          InboundIntegration integration = InboundIntegration.create(id,
              command.workspace(), definition, client.clientId(), actor, now);
          return integrations.add(integration, receipt)
              .onFailure().recoverWithUni(failure -> deleteClientAndFail(
                  command.workspace(), client, failure))
              .replaceWith(new Created(integration, client.clientSecret()));
        });
  }

  private Uni<Void> ensureRoom(WorkspaceId workspace) {
    return integrations.listIn(workspace)
        .invoke(existing -> {
          if (existing.size() >= InboundIntegration.MAX_PER_WORKSPACE) {
            throw IntegrationError.inboundIntegrationLimitReached();
          }
        })
        .replaceWithVoid();
  }

  private Uni<Void> deleteClientAndFail(WorkspaceId workspace,
      MachineClient client, Throwable failure) {
    return clients.delete(client.clientId()).onItemOrFailure()
        .transformToUni((deleted, notDeleted) -> {
          if (notDeleted != null) {
            failure.addSuppressed(notDeleted);
            orphans.left(workspace, client.clientId(), notDeleted);
          }
          return Uni.createFrom().<Void>failure(failure);
        });
  }

  private Uni<Created> replay(IdempotencyReceipt receipt, String fingerprint) {
    receipt.requireSameRequest(fingerprint);
    return integrations
        .find(receipt.workspace(), new IntegrationId(receipt.resultId()))
        .onItem().ifNull().failWith(IntegrationError::notFound)
        .map(integration -> new Created(integration, null));
  }
}
