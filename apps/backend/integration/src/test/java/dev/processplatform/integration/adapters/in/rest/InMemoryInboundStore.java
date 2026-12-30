package dev.processplatform.integration.adapters.in.rest;

import java.time.Instant;
import java.util.List;

import dev.processplatform.integration.core.IntegrationError;
import dev.processplatform.integration.core.application.service.InMemoryInboundIntegrations;
import dev.processplatform.integration.core.application.service.InMemoryInboundReceptions;
import dev.processplatform.integration.core.application.service.InMemoryMachineClients;
import dev.processplatform.integration.core.domain.model.IdempotencyKey;
import dev.processplatform.integration.core.domain.model.IdempotencyReceipt;
import dev.processplatform.integration.core.domain.model.InboundIntegration;
import dev.processplatform.integration.core.domain.model.InboundReception;
import dev.processplatform.integration.core.domain.model.IntegrationId;
import dev.processplatform.integration.core.domain.model.MachineClient;
import dev.processplatform.integration.core.domain.model.PersonId;
import dev.processplatform.integration.core.domain.model.ReceptionPage;
import dev.processplatform.integration.core.domain.model.WorkspaceId;
import dev.processplatform.integration.core.domain.port.out.InboundIntegrations;
import dev.processplatform.integration.core.domain.port.out.InboundReceptions;
import dev.processplatform.integration.core.domain.port.out.MachineClients;
import io.quarkus.test.Mock;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;

/**
 * As portas da integração de entrada nos testes de rota: os fakes do núcleo
 * para
 * as integrações, as recepções e os app clients. {@code identityDown} faz o
 * provedor de identidade falhar, para testar o 503.
 */
@Mock
@ApplicationScoped
public class InMemoryInboundStore
    implements
      InboundIntegrations,
      InboundReceptions,
      MachineClients {

  private InMemoryInboundIntegrations integrations = new InMemoryInboundIntegrations();
  private InMemoryInboundReceptions receptions = new InMemoryInboundReceptions();
  private final InMemoryMachineClients clients = new InMemoryMachineClients();
  private boolean identityDown;

  public void clear() {
    integrations = new InMemoryInboundIntegrations();
    receptions = new InMemoryInboundReceptions();
    identityDown = false;
  }

  public void deleteWorkspace(WorkspaceId deleted) {
    integrations.refuseWritesWhen(deleted::equals);
  }

  public void identityDown(boolean down) {
    identityDown = down;
  }

  public void seed(InboundIntegration integration) {
    integrations.seed(integration);
  }

  Uni<IdempotencyReceipt> findReceipt(WorkspaceId workspace, PersonId actor,
      IdempotencyKey key, Instant now) {
    return integrations.find(workspace, actor, key, now);
  }

  @Override
  public Uni<List<InboundIntegration>> listIn(WorkspaceId workspace) {
    return integrations.listIn(workspace);
  }

  @Override
  public Uni<InboundIntegration> find(WorkspaceId workspace, IntegrationId id) {
    return integrations.find(workspace, id);
  }

  @Override
  public Uni<InboundIntegration> findByClientId(String clientId) {
    return integrations.findByClientId(clientId);
  }

  @Override
  public Uni<Void> add(InboundIntegration integration,
      IdempotencyReceipt receipt) {
    return integrations.add(integration, receipt);
  }

  @Override
  public Uni<Void> change(InboundIntegration integration, long expectedRevision,
      IdempotencyReceipt receipt) {
    return integrations.change(integration, expectedRevision, receipt);
  }

  @Override
  public Uni<Void> disable(InboundIntegration next, long expectedRevision) {
    return integrations.disable(next, expectedRevision);
  }

  @Override
  public Uni<Void> markCredentialErased(InboundIntegration expected,
      Instant at) {
    return integrations.markCredentialErased(expected, at);
  }

  @Override
  public Uni<Void> markRemoval(InboundIntegration integration,
      long expectedRevision) {
    return integrations.markRemoval(integration, expectedRevision);
  }

  @Override
  public Uni<Void> remove(InboundIntegration integration,
      IdempotencyReceipt receipt) {
    return integrations.remove(integration, receipt);
  }

  @Override
  public Uni<Void> save(WorkspaceId workspace, IntegrationId integration,
      InboundReception reception) {
    return receptions.save(workspace, integration, reception);
  }

  @Override
  public Uni<ReceptionPage> latest(WorkspaceId workspace,
      IntegrationId integration, int limit, String cursor) {
    return receptions.latest(workspace, integration, limit, cursor);
  }

  @Override
  public Uni<MachineClient> create(String name, String scope) {
    if (identityDown) {
      return Uni.createFrom().failure(unavailable());
    }
    return clients.create(name, scope);
  }

  @Override
  public Uni<Void> delete(String clientId) {
    if (identityDown) {
      return Uni.createFrom().failure(unavailable());
    }
    return clients.delete(clientId);
  }

  private static IntegrationError unavailable() {
    return IntegrationError.identityProviderUnavailable(
        new IllegalStateException("cognito fora do ar"));
  }
}
