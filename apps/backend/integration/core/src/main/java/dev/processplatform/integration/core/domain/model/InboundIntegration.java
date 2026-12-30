package dev.processplatform.integration.core.domain.model;

import dev.processplatform.integration.core.IntegrationError;
import java.time.Instant;

/**
 * Uma integração de entrada do workspace: um sistema de fora, com o próprio app
 * client do Cognito, que manda mensagens para o {@code board} ou o {@code run}.
 *
 * <p>
 * WHY: {@code removalPending} recusa mensagens antes de o client ser apagado. Se
 * apagar o client falhar, a marca fica, a entrada continua recusada e a remoção
 * pode ser repetida com a mesma revisão.
 */
public record InboundIntegration(IntegrationId id, WorkspaceId workspace,
    InboundDefinition definition, String clientId, long revision,
    boolean removalPending, PersonId createdBy, PersonId updatedBy,
    Instant createdAt, Instant updatedAt, Instant credentialErasedAt) {

  public static final int MAX_PER_WORKSPACE = 20;

  public InboundIntegration(IntegrationId id, WorkspaceId workspace,
      InboundDefinition definition, String clientId, long revision,
      boolean removalPending, PersonId createdBy, PersonId updatedBy,
      Instant createdAt, Instant updatedAt) {
    this(id, workspace, definition, clientId, revision, removalPending,
        createdBy, updatedBy, createdAt, updatedAt, null);
  }

  public static InboundIntegration create(IntegrationId id,
      WorkspaceId workspace, InboundDefinition definition, String clientId,
      PersonId actor, Instant now) {
    return new InboundIntegration(id, workspace, definition, clientId, 1,
        false, actor, actor, now, now);
  }

  public InboundIntegration change(InboundDefinition next, PersonId actor,
      Instant now, long expectedRevision) {
    if (removalPending) {
      throw IntegrationError.inboundIntegrationRemovalPending();
    }
    requireRevision(expectedRevision);
    return new InboundIntegration(id, workspace, next, clientId, revision + 1,
        false, createdBy, actor, createdAt, now, credentialErasedAt);
  }

  public InboundIntegration markedForRemoval() {
    return new InboundIntegration(id, workspace, definition, clientId,
        revision, true, createdBy, updatedBy, createdAt, updatedAt,
        credentialErasedAt);
  }

  /** A integração desligada pela exclusão do workspace. */
  public InboundIntegration disabled(PersonId by, Instant at) {
    InboundDefinition off = new InboundDefinition(definition.name(),
        definition.kind(), definition.target(), false);
    return new InboundIntegration(id, workspace, off, clientId, revision + 1,
        removalPending, createdBy, by, createdAt, at, credentialErasedAt);
  }

  public InboundIntegration withCredentialErased(Instant at) {
    return new InboundIntegration(id, workspace, definition, clientId,
        revision, removalPending, createdBy, updatedBy, createdAt, updatedAt,
        at);
  }

  public void requireRevision(long expectedRevision) {
    if (revision != expectedRevision) {
      throw IntegrationError.preconditionFailed();
    }
  }

  /** Só a integração ligada e fora de remoção aceita mensagens. */
  public boolean acceptsMessages() {
    return definition.enabled() && !removalPending;
  }
}
