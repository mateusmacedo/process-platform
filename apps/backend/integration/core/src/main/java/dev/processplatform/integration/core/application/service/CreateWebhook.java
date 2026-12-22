package dev.processplatform.integration.core.application.service;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;

import dev.processplatform.integration.core.IntegrationError;
import dev.processplatform.integration.core.domain.model.IdempotencyKey;
import dev.processplatform.integration.core.domain.model.IdempotencyReceipt;
import dev.processplatform.integration.core.domain.model.IntegrationPermission;
import dev.processplatform.integration.core.domain.model.PersonId;
import dev.processplatform.integration.core.domain.model.WebhookDefinition;
import dev.processplatform.integration.core.domain.model.WebhookId;
import dev.processplatform.integration.core.domain.model.WebhookSecret;
import dev.processplatform.integration.core.domain.model.WebhookSubscription;
import dev.processplatform.integration.core.domain.model.WorkspaceGrants;
import dev.processplatform.integration.core.domain.model.WorkspaceId;
import dev.processplatform.integration.core.domain.port.out.Grants;
import dev.processplatform.integration.core.domain.port.out.Receipts;
import dev.processplatform.integration.core.domain.port.out.WebhookSecrets;
import dev.processplatform.integration.core.domain.port.out.WebhookSubscriptions;
import io.smallrye.mutiny.Uni;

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

  public record Generators(Supplier<WebhookId> ids,
      Supplier<WebhookSecret> secrets) {
  }

  private final Grants grants;
  private final WebhookSubscriptions subscriptions;
  private final Receipts receipts;
  private final WebhookSecrets secrets;
  private final Clock clock;
  private final boolean plainHttpAllowed;
  private final Generators generators;

  public CreateWebhook(Grants grants, WebhookSubscriptions subscriptions,
      Receipts receipts, WebhookSecrets secrets, Clock clock,
      boolean plainHttpAllowed, Generators generators) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.subscriptions = Objects.requireNonNull(subscriptions, "subscriptions");
    this.receipts = Objects.requireNonNull(receipts, "receipts");
    this.secrets = Objects.requireNonNull(secrets, "secrets");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.plainHttpAllowed = plainHttpAllowed;
    this.generators = Objects.requireNonNull(generators, "generators");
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
    WebhookId id = generators.ids().get();
    WebhookSecret secret = generators.secrets().get();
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
