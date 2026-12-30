package dev.processplatform.integration.core.domain.model;

import java.time.Instant;

import dev.processplatform.integration.core.IntegrationError;

/**
 * Uma inscrição de webhook do workspace (ADR 0048). O segredo de assinatura
 * não está aqui: a inscrição guarda só a referência dele no Secrets Manager.
 *
 * <p>
 * WHY: {@code removalPending} marca a inscrição antes de apagar o segredo. Se o
 * cofre falhar, a marca fica, a entrega não usa a inscrição e a remoção pode
 * ser repetida. A marca não muda a revisão, então o If-Match de quem tenta de
 * novo continua valendo.
 */
public record WebhookSubscription(WebhookId id, WorkspaceId workspace,
    WebhookDefinition definition, String secretRef, long revision,
    boolean removalPending, PersonId createdBy, PersonId updatedBy,
    Instant createdAt, Instant updatedAt) {

  public static final int MAX_PER_WORKSPACE = 20;

  public static WebhookSubscription create(WorkspaceId workspace,
      WebhookId id, WebhookDefinition definition, String secretRef,
      PersonId actor, Instant now) {
    return new WebhookSubscription(id, workspace, definition, secretRef, 1,
        false, actor, actor, now, now);
  }

  public WebhookSubscription change(WebhookDefinition next, PersonId actor,
      Instant now, long expectedRevision) {
    if (removalPending) {
      throw IntegrationError.removalPending();
    }
    requireRevision(expectedRevision);
    return new WebhookSubscription(id, workspace, next, secretRef,
        revision + 1, false, createdBy, actor, createdAt, now);
  }

  public WebhookSubscription markedForRemoval() {
    return new WebhookSubscription(id, workspace, definition, secretRef,
        revision, true, createdBy, updatedBy, createdAt, updatedAt);
  }

  /** A assinatura desligada pela exclusão do workspace. */
  public WebhookSubscription disabled(PersonId by, Instant at) {
    WebhookDefinition off = new WebhookDefinition(definition.name(),
        definition.url(), definition.events(), false);
    return new WebhookSubscription(id, workspace, off, secretRef, revision + 1,
        removalPending, createdBy, by, createdAt, at);
  }

  public void requireRevision(long expectedRevision) {
    if (revision != expectedRevision) {
      throw IntegrationError.preconditionFailed();
    }
  }
}
