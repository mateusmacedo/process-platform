package dev.processplatform.access.core.application.service;

import java.util.Objects;

import dev.processplatform.access.core.domain.model.Actor;
import dev.processplatform.access.core.domain.model.AgentOperators;
import dev.processplatform.access.core.domain.model.ExpectedRevision;
import dev.processplatform.access.core.domain.model.Grants;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import dev.processplatform.access.core.domain.port.out.AgentOperatorsSettings;
import dev.processplatform.idempotency.Receipts;
import io.smallrye.mutiny.Uni;

/**
 * Liga ou desliga os agentes operadores do workspace. O cadastro dos agentes
 * fica guardado nos dois casos.
 */
public final class SwitchAgentOperators {

  public record Command(Actor actor, WorkspaceId workspace, boolean enabled,
      ExpectedRevision revision) {
  }

  private final ResolveGrants resolveGrants;
  private final AgentOperatorsSettings settings;
  private final Receipts receipts;

  public SwitchAgentOperators(ResolveGrants resolveGrants,
      AgentOperatorsSettings settings, Receipts receipts) {
    this.resolveGrants = Objects.requireNonNull(resolveGrants,
        "resolveGrants");
    this.settings = Objects.requireNonNull(settings, "settings");
    this.receipts = Objects.requireNonNull(receipts, "receipts");
  }

  public Uni<Replayable<AgentOperators>> execute(Command command,
      CommandKey key) {
    Objects.requireNonNull(key, "key");
    KeyedCommand keyed = KeyedCommand.of(receipts, command.actor(), key);
    return keyed.run(() -> manager(command),
        receipt -> receipt.result(AgentOperators.class),
        () -> current(command)
            .map(read -> read.switchedTo(command.enabled()))
            .flatMap(changed -> settings.save(command.workspace(), changed,
                keyed.receipt(changed.savedAs(changed.version() + 1)))));
  }

  private Uni<Grants> manager(Command command) {
    return resolveGrants.execute(command.actor(), command.workspace())
        .invoke(Grants::requireWorkspaceManagement);
  }

  private Uni<AgentOperators> current(Command command) {
    return manager(command)
        .flatMap(grants -> settings.find(command.workspace()))
        .invoke(read -> command.revision().requireMatches(read.version(),
            "A chave dos agentes"));
  }
}
