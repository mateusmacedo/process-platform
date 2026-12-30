package dev.processplatform.assistance.core.domain.model;

import java.time.Instant;
import java.util.Objects;

import dev.processplatform.assistance.core.AssistanceError;
import dev.processplatform.inference.domain.model.InferenceProvider;

/**
 * A operação assistida de um espaço de trabalho: a chave
 * {@code assisted_operations} e o fornecedor escolhido.
 *
 * <p>
 * NOTE: {@code provider} é nulo enquanto ninguém escolheu, e
 * {@code enabledSince} é nulo com a chave desligada. O espaço que nunca mexeu
 * nela tem revisão zero e nada gravado.
 */
public record AssistanceSettings(WorkspaceId workspace, boolean enabled,
    InferenceProvider provider, long revision, Instant enabledSince,
    PersonId changedBy, Instant changedAt) {

  public AssistanceSettings {
    Objects.requireNonNull(workspace, "workspace");
  }

  public static AssistanceSettings untouched(WorkspaceId workspace) {
    return new AssistanceSettings(workspace, false, null, 0, null, null,
        null);
  }

  /**
   * Liga, desliga ou troca o fornecedor, se a revisão lida ainda for a gravada.
   */
  public AssistanceSettings change(boolean enable,
      InferenceProvider newProvider, long expectedRevision, PersonId actor,
      Instant now) {
    if (revision != expectedRevision) {
      throw AssistanceError.preconditionFailed();
    }
    if (enable && newProvider == null) {
      throw AssistanceError.providerRequired();
    }
    return new AssistanceSettings(workspace, enable, newProvider,
        revision + 1, sinceWhen(enable, now), actor, now);
  }

  private Instant sinceWhen(boolean enable, Instant now) {
    if (!enable) {
      return null;
    }
    return enabled ? enabledSince : now;
  }

  public void requireEnabled() {
    if (!enabled) {
      throw AssistanceError.assistanceDisabled();
    }
  }

  /**
   * A chave está ligada desde antes deste pedido.
   *
   * <p>
   * WHY: desligar invalida o que ainda não foi aplicado, e ligar de novo não
   * traz de volta a sugestão de antes.
   */
  public boolean covers(Instant requestedAt) {
    return enabled && !requestedAt.isBefore(enabledSince);
  }
}
