package dev.processplatform.integration.adapters.in.rest;

import java.time.Instant;

import com.fasterxml.jackson.annotation.JsonInclude;

import dev.processplatform.integration.core.domain.model.InboundDefinition;
import dev.processplatform.integration.core.domain.model.InboundIntegration;
import dev.processplatform.integration.core.domain.model.InboundKind;
import dev.processplatform.integration.core.domain.model.InboundTarget;

/**
 * A integração de entrada na API. {@code clientSecret} e {@code tokenUrl} só
 * saem
 * na resposta da criação, e só na primeira vez: a repetição com a mesma chave
 * não os devolve (ADR 0048).
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record InboundIntegrationResponse(String id, String name, String kind,
    Target target, boolean enabled, boolean removalPending, String clientId,
    String scope, String eventsPath, long revision, Instant createdAt,
    Instant updatedAt, String clientSecret, String tokenUrl) {

  /** O alvo do cartão; só existe no tipo {@code CREATE_CARD}. */
  public record Target(String boardId, String columnId) {
  }

  static InboundIntegrationResponse of(InboundIntegration integration,
      String scope, String tokenUrl, String clientSecret) {
    InboundDefinition definition = integration.definition();
    String workspace = integration.workspace().value();
    String id = integration.id().value();
    return new InboundIntegrationResponse(id, definition.name(),
        definition.kind().name(), targetOf(definition),
        definition.enabled(), integration.removalPending(),
        integration.clientId(), scope,
        "/v1/workspaces/" + workspace + "/inbound-integrations/" + id
            + "/events",
        integration.revision(), integration.createdAt(),
        integration.updatedAt(), clientSecret, tokenUrl);
  }

  private static Target targetOf(InboundDefinition definition) {
    if (definition.kind() != InboundKind.CREATE_CARD) {
      return null;
    }
    InboundTarget target = definition.target();
    return new Target(target.boardId(), target.columnId());
  }
}
