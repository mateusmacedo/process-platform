package dev.processplatform.integration.core.application.service;

import java.util.Objects;
import java.util.Optional;

import dev.processplatform.integration.core.domain.model.ActiveInboundClient;
import dev.processplatform.integration.core.domain.model.InboundIntegration;
import dev.processplatform.integration.core.domain.port.out.InboundIntegrations;
import io.smallrye.mutiny.Uni;

/**
 * Acha a integração ativa de um {@code clientId} que chegou com o token de
 * máquina. Devolve vazio para integração desligada, em remoção ou inexistente.
 *
 * <p>
 * WHY: este caso de uso não passa pela porta {@code Grants}. A credencial da
 * entrada é de máquina, e a permissão dela é o próprio app client, que o
 * Cognito
 * valida antes do pedido chegar aqui.
 */
public final class FindActiveInboundClient {

  private final InboundIntegrations integrations;

  public FindActiveInboundClient(InboundIntegrations integrations) {
    this.integrations = Objects.requireNonNull(integrations, "integrations");
  }

  public Uni<Optional<ActiveInboundClient>> execute(String clientId) {
    if (clientId == null || clientId.isBlank()) {
      return Uni.createFrom().item(Optional.empty());
    }
    return integrations.findByClientId(clientId).map(this::activeOf);
  }

  private Optional<ActiveInboundClient> activeOf(InboundIntegration found) {
    if (found == null || !found.acceptsMessages()) {
      return Optional.empty();
    }
    return Optional.of(ActiveInboundClient.of(found));
  }
}
