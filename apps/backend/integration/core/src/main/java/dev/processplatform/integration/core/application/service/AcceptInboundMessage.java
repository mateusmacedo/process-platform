package dev.processplatform.integration.core.application.service;

import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;

import dev.processplatform.integration.core.IntegrationError;
import dev.processplatform.integration.core.IntegrationError.FieldRefusal;
import dev.processplatform.integration.core.domain.model.ActiveInboundClient;
import dev.processplatform.integration.core.domain.model.InboundAcceptance;
import dev.processplatform.integration.core.domain.model.InboundIntake;
import dev.processplatform.integration.core.domain.model.InboundMessage;
import dev.processplatform.integration.core.domain.model.InboundPayload;
import dev.processplatform.integration.core.domain.model.InboundReception;
import dev.processplatform.integration.core.domain.model.IntegrationId;
import dev.processplatform.integration.core.domain.model.SenderKey;
import dev.processplatform.integration.core.domain.model.WorkspaceId;
import dev.processplatform.integration.core.domain.port.out.InboundAcceptances;
import dev.processplatform.integration.core.domain.port.out.InboundReceptions;
import io.smallrye.mutiny.Uni;

/**
 * Aceita uma mensagem de entrada externa: confere a credencial com a integração
 * ativa, valida a carga pelo tipo dela e grava a mensagem na outbox e a
 * recepção
 * numa só transação, de forma idempotente pela chave do remetente.
 *
 * <p>
 * WHY: a recusa por integração desligada, em remoção ou que não bate com a rota
 * sai com o mesmo erro, para não revelar se a integração existe. A recusa por
 * carga inválida fica registrada como recepção, para o painel mostrar; a chave
 * inválida e a credencial recusada não viram recepção, porque não há remetente
 * nem integração identificados.
 */
public final class AcceptInboundMessage {

  /** O pedido de entrada, já com a credencial e a rota lidas pelo adaptador. */
  public record Command(WorkspaceId workspace, IntegrationId integration,
      String clientId, String senderKey, String requestId,
      Map<String, ?> body) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(integration, "integration");
      Objects.requireNonNull(requestId, "requestId");
      Objects.requireNonNull(body, "body");
    }
  }

  private final FindActiveInboundClient findActiveClient;
  private final InboundReceptions receptions;
  private final InboundAcceptances acceptances;
  private final Clock clock;
  private final DeletedWorkspaces deletedWorkspaces;

  public AcceptInboundMessage(FindActiveInboundClient findActiveClient,
      InboundReceptions receptions, InboundAcceptances acceptances,
      Clock clock, DeletedWorkspaces deletedWorkspaces) {
    this.findActiveClient = Objects.requireNonNull(findActiveClient,
        "findActiveClient");
    this.receptions = Objects.requireNonNull(receptions, "receptions");
    this.acceptances = Objects.requireNonNull(acceptances, "acceptances");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.deletedWorkspaces = Objects.requireNonNull(deletedWorkspaces,
        "deletedWorkspaces");
  }

  public Uni<InboundAcceptance> execute(Command command) {
    SenderKey senderKey = new SenderKey(command.senderKey());
    return findActiveClient.execute(command.clientId())
        .chain(found -> {
          Optional<ActiveInboundClient> active = found
              .filter(integration -> belongsTo(integration, command));
          if (active.isEmpty()) {
            return refused(command.workspace());
          }
          return refuseDeleted(command.workspace())
              .chain(() -> accept(command, active.get(), senderKey));
        });
  }

  /**
   * WHY: a exclusão do workspace desliga a integração, e a recusa continua a
   * dizer no log e na medida que o motivo é a exclusão; a resposta a quem
   * chamou é a mesma. Só a marca local é lida, para uma credencial qualquer
   * não provocar consulta ao {@code access}.
   */
  private Uni<InboundAcceptance> refused(WorkspaceId workspace) {
    return deletedWorkspaces.marked(workspace)
        .flatMap(deleted -> Uni.createFrom()
            .failure(Boolean.TRUE.equals(deleted)
                ? IntegrationError.workspaceDeleted()
                : IntegrationError.inboundMessageRefused()));
  }

  private Uni<Void> refuseDeleted(WorkspaceId workspace) {
    return deletedWorkspaces.contains(workspace)
        .flatMap(deleted -> Boolean.TRUE.equals(deleted)
            ? Uni.createFrom().failure(IntegrationError.workspaceDeleted())
            : Uni.createFrom().voidItem());
  }

  private Uni<InboundAcceptance> accept(Command command,
      ActiveInboundClient active, SenderKey senderKey) {
    Instant now = clock.instant();
    InboundPayload payload;
    try {
      payload = InboundPayload.parse(active.kind(), command.body());
    } catch (IntegrationError refusal) {
      return receptions.save(command.workspace(), command.integration(),
          new InboundReception(now, senderKey.value(),
              InboundReception.Outcome.REJECTED, reasonOf(refusal),
              active.kind(), null))
          .chain(() -> Uni.createFrom().failure(refusal));
    }
    InboundMessage message = InboundMessage.of(active, senderKey, payload,
        command.requestId(), now);
    InboundReception reception = new InboundReception(now, senderKey.value(),
        InboundReception.Outcome.ACCEPTED, null, active.kind(),
        payload.summary());
    return acceptances.accept(new InboundIntake(command.workspace(),
        command.integration(), senderKey, payload.fingerprint(), message,
        reception));
  }

  private static boolean belongsTo(ActiveInboundClient active,
      Command command) {
    return active.workspace().equals(command.workspace())
        && active.id().equals(command.integration());
  }

  /** O motivo da recusa, campo a campo, sem a carga. */
  private static String reasonOf(IntegrationError refusal) {
    return refusal.fields().stream()
        .map(FieldRefusal::message)
        .collect(Collectors.joining(" "));
  }
}
