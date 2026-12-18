package dev.playground.integration.core.application.service;

import dev.playground.integration.core.IntegrationError;
import dev.playground.integration.core.domain.model.IdempotencyKey;
import dev.playground.integration.core.domain.model.IdempotencyReceipt;
import dev.playground.integration.core.domain.model.IntegrationPermission;
import dev.playground.integration.core.domain.model.PersonId;
import dev.playground.integration.core.domain.model.WebhookDefinition;
import dev.playground.integration.core.domain.model.WebhookId;
import dev.playground.integration.core.domain.model.WebhookSecret;
import dev.playground.integration.core.domain.model.WebhookSubscription;
import dev.playground.integration.core.domain.model.WorkspaceGrants;
import dev.playground.integration.core.domain.model.WorkspaceId;
import dev.playground.integration.core.domain.port.out.Grants;
import dev.playground.integration.core.domain.port.out.Receipts;
import dev.playground.integration.core.domain.port.out.WebhookSecrets;
import dev.playground.integration.core.domain.port.out.WebhookSubscriptions;
import io.smallrye.mutiny.Uni;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * Cria uma inscrição e o segredo de assinatura. O segredo sai na resposta uma
 * vez; a repetição com a mesma {@code Idempotency-Key} devolve a inscrição sem
 * ele.
 *
 * <p>
 * WHY: o recibo é lido antes de gerar e gravar o segredo, para que a repetição
 * não crie um segundo segredo nem o devolva de novo.
 */
public final class CreateWebhook {

  private static final String OPERATION = "create-webhook";

  /** A inscrição nova; {@code secret} é nulo quando é repetição. */
  public record Created(WebhookSubscription subscription,
      WebhookSecret secret) {
  }

  public record Command(WorkspaceId workspace, IdempotencyKey idempotencyKey,
      String name, String url, List<String> events, Boolean enabled) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(idempotencyKey, "idempotencyKey");
    }
  }

  private final Grants grants;
  private final WebhookSubscriptions subscriptions;
  private final Receipts receipts;
  private final WebhookSecrets secrets;
  private final Clock clock;
  private final boolean plainHttpAllowed;
  private final Supplier<WebhookId> newId;
  private final Supplier<WebhookSecret> newSecret;

  public CreateWebhook(Grants grants, WebhookSubscriptions subscriptions,
      Receipts receipts, WebhookSecrets secrets, Clock clock,
      boolean plainHttpAllowed, Supplier<WebhookId> newId,
      Supplier<WebhookSecret> newSecret) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.subscriptions = Objects.requireNonNull(subscriptions, "subscriptions");
    this.receipts = Objects.requireNonNull(receipts, "receipts");
    this.secrets = Objects.requireNonNull(secrets, "secrets");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.plainHttpAllowed = plainHttpAllowed;
    this.newId = Objects.requireNonNull(newId, "newId");
    this.newSecret = Objects.requireNonNull(newSecret, "newSecret");
  }

  public Uni<Created> execute(Command command) {
    Instant now = clock.instant();
    return grants.in(command.workspace())
        .invoke(granted -> granted.require(
            IntegrationPermission.MANAGE_WORKSPACE))
        .flatMap(granted -> {
          WebhookDefinition definition = WebhookDefinition.of(command.name(),
              command.url(), command.events(),
              command.enabled() == null || command.enabled(),
              plainHttpAllowed);
          String fingerprint = definition.fingerprint(OPERATION, "");
          return receipts.find(command.workspace(), granted.person(),
              command.idempotencyKey(), now)
              .flatMap(receipt -> receipt == null
                  ? create(granted, command, definition, fingerprint, now)
                  : replay(receipt, fingerprint));
        });
  }

  private Uni<Created> create(WorkspaceGrants granted, Command command,
      WebhookDefinition definition, String fingerprint, Instant now) {
    WebhookId id = newId.get();
    WebhookSecret secret = newSecret.get();
    PersonId actor = granted.person();
    IdempotencyReceipt receipt = IdempotencyReceipt.of(command.workspace(),
        actor, command.idempotencyKey(), fingerprint, id.value(), now);
    return secrets.store(command.workspace(), id, secret)
        .flatMap(reference -> {
          WebhookSubscription subscription = WebhookSubscription.create(
              command.workspace(), id, definition, reference, actor, now);
          return subscriptions.add(subscription, receipt)
              .onFailure().recoverWithUni(failure -> SecretRollback
                  .failAfterRemoving(secrets, command.workspace(), id, failure))
              .replaceWith(new Created(subscription, secret));
        });
  }

  private Uni<Created> replay(IdempotencyReceipt receipt, String fingerprint) {
    receipt.requireSameRequest(fingerprint);
    return subscriptions
        .find(receipt.workspace(), new WebhookId(receipt.resultId()))
        .onItem().ifNull().failWith(IntegrationError::notFound)
        .map(subscription -> new Created(subscription, null));
  }
}
