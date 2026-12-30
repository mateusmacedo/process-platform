package dev.processplatform.assistance.core.application.service;

import dev.processplatform.assistance.core.domain.model.AssistancePermission;
import java.util.Objects;

import dev.processplatform.assistance.core.domain.model.AssistanceSettings;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import dev.processplatform.assistance.core.domain.port.out.Grants;
import dev.processplatform.assistance.core.domain.port.out.SettingsStore;
import io.smallrye.mutiny.Uni;

/**
 * Lê a configuração da operação assistida do espaço. Qualquer membro lê,
 * porque é por ela que o painel sabe se mostra as ações de assistência; o
 * gasto do mês é só de quem administra o espaço.
 */
public final class ReadSettings {

  /** A configuração lida e se o gasto do mês acompanha a resposta. */
  public record Seen(AssistanceSettings settings, boolean showsSpend) {
  }

  private final Grants grants;
  private final SettingsStore settings;

  public ReadSettings(Grants grants, SettingsStore settings) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.settings = Objects.requireNonNull(settings, "settings");
  }

  public Uni<Seen> execute(WorkspaceId workspace) {
    return grants.in(workspace).flatMap(granted -> settings.of(workspace)
        .map(current -> new Seen(current,
            granted.holds(AssistancePermission.MANAGE_WORKSPACE))));
  }
}
