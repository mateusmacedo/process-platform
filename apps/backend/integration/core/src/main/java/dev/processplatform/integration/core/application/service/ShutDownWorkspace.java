package dev.processplatform.integration.core.application.service;

import java.time.Clock;
import java.util.Objects;

import dev.processplatform.integration.core.domain.model.WorkspaceClosure;
import dev.processplatform.integration.core.domain.port.out.InboundIntegrations;
import dev.processplatform.integration.core.domain.port.out.MachineClients;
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

  private final WorkspaceClosures closures;
  private final InboundIntegrations integrations;
  private final MachineClients clients;
  private final WebhookSubscriptions subscriptions;
  private final Clock clock;

  public ShutDownWorkspace(WorkspaceClosures closures,
      InboundIntegrations integrations, MachineClients clients,
      WebhookSubscriptions subscriptions, Clock clock) {
    this.closures = Objects.requireNonNull(closures, "closures");
    this.integrations = Objects.requireNonNull(integrations, "integrations");
    this.clients = Objects.requireNonNull(clients, "clients");
    this.subscriptions = Objects.requireNonNull(subscriptions, "subscriptions");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  public Uni<Report> execute(WorkspaceClosure closure) {
    throw new UnsupportedOperationException("GH-322");
  }
}
