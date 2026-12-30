package dev.processplatform.integration.core.application.service;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;

import dev.processplatform.integration.core.domain.model.InboundIntegration;
import dev.processplatform.integration.core.domain.model.WebhookSubscription;
import dev.processplatform.integration.core.domain.model.WorkspaceClosure;
import dev.processplatform.integration.core.domain.port.out.InboundIntegrations;
import dev.processplatform.integration.core.domain.port.out.MachineClientRemoval;
import dev.processplatform.integration.core.domain.port.out.WebhookSubscriptions;
import dev.processplatform.integration.core.domain.port.out.WorkspaceClosures;
import io.smallrye.mutiny.Uni;

/**
 * O que o workspace excluído deixa de fazer: grava a marca, apaga a credencial
 * das integrações de entrada e desliga elas e as assinaturas de webhook. Nada é
 * apagado do banco (ADR 0046).
 */
public final class ShutDownWorkspace {

  /** O que esta entrega fez; a repetição não conta o que já estava feito. */
  public record Report(int erased, int integrations, int subscriptions) {
  }

  /** As contagens da entrega em curso. */
  public static final class Progress {

    private final AtomicInteger erased = new AtomicInteger();
    private final AtomicInteger integrations = new AtomicInteger();
    private final AtomicInteger subscriptions = new AtomicInteger();

    public Report report() {
      return new Report(erased.get(), integrations.get(), subscriptions.get());
    }
  }

  private final WorkspaceClosures closures;
  private final InboundIntegrations integrations;
  private final MachineClientRemoval clients;
  private final WebhookSubscriptions subscriptions;
  private final Clock clock;

  public ShutDownWorkspace(WorkspaceClosures closures,
      InboundIntegrations integrations, MachineClientRemoval clients,
      WebhookSubscriptions subscriptions, Clock clock) {
    this.closures = Objects.requireNonNull(closures, "closures");
    this.integrations = Objects.requireNonNull(integrations, "integrations");
    this.clients = Objects.requireNonNull(clients, "clients");
    this.subscriptions = Objects.requireNonNull(subscriptions, "subscriptions");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  public Uni<Report> execute(WorkspaceClosure closure) {
    return execute(closure, new Progress());
  }

  /**
   * NOTE: {@code progress} guarda o que já foi feito também quando a entrega
   * falha no meio.
   */
  public Uni<Report> execute(WorkspaceClosure closure, Progress progress) {
    return closures.record(closure)
        .chain(() -> integrations.listIn(closure.workspace()))
        .chain(found -> oneByOne(found,
            integration -> shut(integration, closure, progress)))
        .chain(() -> subscriptions.listIn(closure.workspace()))
        .chain(found -> oneByOne(found,
            subscription -> shut(subscription, closure, progress)))
        .map(done -> progress.report());
  }

  private static <T> Uni<Void> oneByOne(List<T> items,
      Function<T, Uni<Void>> step) {
    Uni<Void> chain = Uni.createFrom().voidItem();
    for (T item : items) {
      chain = chain.chain(() -> step.apply(item));
    }
    return chain;
  }

  private Uni<Void> shut(InboundIntegration integration,
      WorkspaceClosure closure, Progress progress) {
    return erased(integration, progress)
        .chain(current -> disabled(current, closure, progress));
  }

  private Uni<InboundIntegration> erased(InboundIntegration integration,
      Progress progress) {
    if (integration.credentialErasedAt() != null) {
      return Uni.createFrom().item(integration);
    }
    Instant now = clock.instant();
    return clients.delete(integration.clientId())
        .chain(() -> integrations.markCredentialErased(integration, now))
        .invoke(() -> progress.erased.incrementAndGet())
        .map(done -> integration.withCredentialErased(now));
  }

  private Uni<Void> disabled(InboundIntegration integration,
      WorkspaceClosure closure, Progress progress) {
    if (!integration.acceptsMessages()) {
      return Uni.createFrom().voidItem();
    }
    InboundIntegration next = integration.disabled(closure.deletedBy(),
        clock.instant());
    return integrations.disable(next, integration.revision())
        .invoke(() -> progress.integrations.incrementAndGet());
  }

  private Uni<Void> shut(WebhookSubscription subscription,
      WorkspaceClosure closure, Progress progress) {
    if (!subscription.definition().enabled() || subscription.removalPending()) {
      return Uni.createFrom().voidItem();
    }
    WebhookSubscription next = subscription.disabled(closure.deletedBy(),
        clock.instant());
    return subscriptions.disable(next, subscription.revision())
        .invoke(() -> progress.subscriptions.incrementAndGet());
  }
}
