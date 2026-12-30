package dev.processplatform.integration.core.application.service;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Objects;
import java.util.Optional;
import java.util.function.DoubleSupplier;

import dev.processplatform.integration.core.domain.model.DeliveryAttempt;
import dev.processplatform.integration.core.domain.model.OutboundWebhook;
import dev.processplatform.integration.core.domain.model.RetryPolicy;
import dev.processplatform.integration.core.domain.model.SendResult;
import dev.processplatform.integration.core.domain.model.WebhookDelivery;
import dev.processplatform.integration.core.domain.model.WebhookPayload;
import dev.processplatform.integration.core.domain.model.WebhookSecret;
import dev.processplatform.integration.core.domain.model.WebhookSignature;
import dev.processplatform.integration.core.domain.model.WebhookSubscription;
import dev.processplatform.integration.core.domain.port.out.WebhookDeliveries;
import dev.processplatform.integration.core.domain.port.out.WebhookSecrets;
import dev.processplatform.integration.core.domain.port.out.WebhookSender;
import dev.processplatform.integration.core.domain.port.out.WebhookSubscriptions;
import io.smallrye.mutiny.Uni;

/**
 * Faz uma tentativa de envio de uma entrega: marca a tentativa em andamento,
 * assina e envia, e grava o resultado. Quem decide a próxima tentativa é a
 * política de retentativa; quem a dispara depois é a varredura.
 *
 * <p>
 * WHY: a tentativa só age sobre a posição que a mensagem esperava. A marcação
 * como em andamento é uma escrita condicional, então duas entregas da mesma
 * mensagem não enviam duas vezes ao mesmo tempo, e a gravação do resultado só
 * vale se a tentativa ainda for a dona da entrega.
 *
 * <p>
 * NOTE: transições. Pendente ou em andamento, na posição esperada: marca em
 * andamento e conta a tentativa; sem inscrição ou com a inscrição desligada ou
 * removida: falha definitiva; 2xx: entregue; destino recusado: falha
 * definitiva;
 * outra resposta ou falha de rede: pendente na próxima data, ou falha ao
 * esgotar
 * o limite. Qualquer posição diferente: nada.
 */
public final class AttemptDelivery {

  public enum Outcome {
    SKIPPED,
    CONFLICT,
    DELIVERED,
    RETRY_SCHEDULED,
    FAILED,
    WORKSPACE_DELETED
  }

  private final WebhookDeliveries deliveries;
  private final WebhookSubscriptions subscriptions;
  private final WebhookSecrets secrets;
  private final WebhookSender sender;
  private final Clock clock;
  private final DoubleSupplier random;
  private final DeletedWorkspaces deletedWorkspaces;

  public AttemptDelivery(WebhookDeliveries deliveries,
      WebhookSubscriptions subscriptions, WebhookSecrets secrets,
      WebhookSender sender, Clock clock, DoubleSupplier random) {
    this(deliveries, subscriptions, secrets, sender, clock, random,
        DeletedWorkspaces.none());
  }

  public AttemptDelivery(WebhookDeliveries deliveries,
      WebhookSubscriptions subscriptions, WebhookSecrets secrets,
      WebhookSender sender, Clock clock, DoubleSupplier random,
      DeletedWorkspaces deletedWorkspaces) {
    this.deliveries = Objects.requireNonNull(deliveries, "deliveries");
    this.subscriptions = Objects.requireNonNull(subscriptions, "subscriptions");
    this.secrets = Objects.requireNonNull(secrets, "secrets");
    this.sender = Objects.requireNonNull(sender, "sender");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.random = Objects.requireNonNull(random, "random");
    this.deletedWorkspaces = Objects.requireNonNull(deletedWorkspaces,
        "deletedWorkspaces");
  }

  public Uni<Outcome> execute(DeliveryAttempt attempt) {
    return deliveries.find(attempt.workspace(), attempt.webhook(),
        attempt.delivery())
        .flatMap(current -> current == null || !expects(current, attempt)
            ? Uni.createFrom().item(Outcome.SKIPPED)
            : unlessDeleted(current));
  }

  /**
   * WHY: a conferência vem antes da reserva, para a consulta sem resposta não
   * gastar tentativa.
   */
  private Uni<Outcome> unlessDeleted(WebhookDelivery current) {
    return deletedWorkspaces.contains(current.workspace())
        .flatMap(deleted -> Boolean.TRUE.equals(deleted)
            ? finish(current, current.failed(null, "espaco_excluido"),
                Outcome.WORKSPACE_DELETED)
            : claim(current, clock.instant()));
  }

  private static boolean expects(WebhookDelivery current,
      DeliveryAttempt attempt) {
    return current.state().isOpen()
        && current.attempts() == attempt.attempts()
        && attempt.dueAt().equals(current.nextAttemptAt());
  }

  private Uni<Outcome> claim(WebhookDelivery current, Instant now) {
    WebhookDelivery claimed = current.claimed(leaseFrom(now));
    return deliveries.replace(current, claimed)
        .flatMap(written -> Boolean.TRUE.equals(written)
            ? send(claimed, now)
            : Uni.createFrom().item(Outcome.CONFLICT));
  }

  private Uni<Outcome> send(WebhookDelivery claimed, Instant now) {
    return subscriptions.find(claimed.workspace(), claimed.webhook())
        .flatMap(subscription -> {
          if (subscription == null || subscription.removalPending()) {
            return finish(claimed, claimed.failed(null, "inscricao_removida"),
                Outcome.FAILED);
          }
          if (!subscription.definition().enabled()) {
            return finish(claimed, claimed.failed(null, "inscricao_desligada"),
                Outcome.FAILED);
          }
          return secrets.read(claimed.workspace(), claimed.webhook())
              .flatMap(secret -> secret == null
                  ? retryOrFail(claimed, now, null, "segredo_indisponivel")
                  : signAndSend(claimed, subscription, secret, now));
        });
  }

  private Uni<Outcome> signAndSend(WebhookDelivery claimed,
      WebhookSubscription subscription, WebhookSecret secret, Instant now) {
    String payload = WebhookPayload.render(claimed);
    long timestamp = now.getEpochSecond();
    String signature = WebhookSignature.sign(secret, claimed.id().value(),
        timestamp, payload);
    OutboundWebhook request = new OutboundWebhook(
        subscription.definition().url(), claimed.id().value(), timestamp,
        signature, payload);
    return sender.send(request).flatMap(result -> settle(claimed, now, result));
  }

  private Uni<Outcome> settle(WebhookDelivery claimed, Instant now,
      SendResult result) {
    return switch (result) {
      case SendResult.Responded responded when isSuccess(responded.status()) ->
        finish(claimed,
            claimed.delivered(responded.status(), responded.summary()),
            Outcome.DELIVERED);
      case SendResult.Responded(int status, String summary) ->
        retryOrFail(claimed, now, status, summary);
      case SendResult.Refused(String code) -> finish(claimed,
          claimed.failed(null, code), Outcome.FAILED);
      case SendResult.Failed(String reason) ->
        retryOrFail(claimed, now, null, reason);
    };
  }

  private static boolean isSuccess(int status) {
    return status >= 200 && status < 300;
  }

  private Uni<Outcome> retryOrFail(WebhookDelivery claimed, Instant now,
      Integer status, String summary) {
    Optional<Instant> next = RetryPolicy.nextAttemptAt(claimed.attempts(),
        now, random);
    if (next.isPresent()) {
      return finish(claimed, claimed.retryAt(next.get(), status, summary),
          Outcome.RETRY_SCHEDULED);
    }
    return finish(claimed, claimed.failed(status, summary), Outcome.FAILED);
  }

  private Uni<Outcome> finish(WebhookDelivery claimed, WebhookDelivery next,
      Outcome outcome) {
    return deliveries.replace(claimed, next)
        .map(written -> Boolean.TRUE.equals(written)
            ? outcome
            : Outcome.CONFLICT);
  }

  private static Instant leaseFrom(Instant now) {
    return now.plus(RetryPolicy.LEASE).truncatedTo(ChronoUnit.MILLIS);
  }
}
