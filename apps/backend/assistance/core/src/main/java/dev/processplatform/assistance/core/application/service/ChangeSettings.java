package dev.processplatform.assistance.core.application.service;

import java.time.Clock;
import java.util.Objects;

import dev.processplatform.assistance.core.domain.model.AssistancePermission;
import dev.processplatform.assistance.core.domain.model.AssistanceSettings;
import dev.processplatform.assistance.core.domain.model.WorkspaceGrants;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import dev.processplatform.assistance.core.domain.port.out.Grants;
import dev.processplatform.assistance.core.domain.port.out.SettingsStore;
import dev.processplatform.idempotency.IdempotencyKey;
import dev.processplatform.idempotency.NewReceipt;
import dev.processplatform.idempotency.ReceiptScope;
import dev.processplatform.idempotency.Replay;
import dev.processplatform.inference.domain.model.InferenceProvider;
import io.smallrye.mutiny.Uni;

/**
 * Liga, desliga ou troca o fornecedor da operação assistida do espaço, se a
 * revisão lida ainda for a gravada (If-Match). Só quem administra o espaço.
 *
 * <p>
 * NOTE: a repetição com a mesma chave devolve o que a primeira gravou, e não a
 * recusa da revisão que ela própria mudou.
 */
public final class ChangeSettings {

  /**
   * A chave de repetição do pedido e a impressão dele.
   */
  public record Repeat(IdempotencyKey key, String requestHash) {

    public Repeat {
      Objects.requireNonNull(key, "key");
      Objects.requireNonNull(requestHash, "requestHash");
    }
  }

  /**
   * A configuração nova, inteira.
   *
   * @param provider
   *          o fornecedor escolhido, ou nulo quando ninguém escolheu
   * @param repeat
   *          a chave de repetição do pedido
   */
  public record Command(WorkspaceId workspace, boolean enabled,
      InferenceProvider provider, long expectedRevision, Repeat repeat) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(repeat, "repeat");
    }
  }

  private final Grants grants;
  private final SettingsStore settings;
  private final Clock clock;

  public ChangeSettings(Grants grants, SettingsStore settings, Clock clock) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.settings = Objects.requireNonNull(settings, "settings");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  public Uni<AssistanceSettings> execute(Command command) {
    return grants.in(command.workspace())
        .invoke(granted -> granted
            .require(AssistancePermission.MANAGE_WORKSPACE))
        .flatMap(granted -> changeOnce(command, granted));
  }

  private Uni<AssistanceSettings> changeOnce(Command command,
      WorkspaceGrants granted) {
    ReceiptScope scope = new ReceiptScope(
        command.workspace().value() + "#" + granted.person().value(),
        command.repeat().key());
    return saved(command, scope).onItem().ifNull()
        .switchTo(() -> change(command, granted, scope).onFailure()
            .recoverWithUni(failure -> savedOr(command, scope, failure)));
  }

  private Uni<AssistanceSettings> saved(Command command, ReceiptScope scope) {
    return Replay
        .find(asked -> settings.receiptOf(command.workspace(), asked), scope,
            command.repeat().requestHash())
        .map(found -> found == null
            ? null
            : found.result(AssistanceSettings.class));
  }

  /**
   * WHY: quem perde a disputa pela mesma chave falha na revisão que a ganhadora
   * já mudou; por isso o recibo é relido antes de a falha sair.
   */
  private Uni<AssistanceSettings> savedOr(Command command, ReceiptScope scope,
      Throwable failure) {
    return saved(command, scope).onItem().ifNull().failWith(() -> failure);
  }

  private Uni<AssistanceSettings> change(Command command,
      WorkspaceGrants granted, ReceiptScope scope) {
    return settings.of(command.workspace())
        .map(current -> current.change(command.enabled(), command.provider(),
            command.expectedRevision(), granted.person(), clock.instant()))
        .flatMap(changed -> settings
            .save(changed,
                new NewReceipt(scope, command.repeat().requestHash(), changed))
            .replaceWith(changed));
  }
}
