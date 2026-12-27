package dev.processplatform.run.persistence;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import dev.processplatform.outbox.ChangeLog;
import dev.processplatform.outbox.Messages;
import dev.processplatform.outbox.OutboxEvent;
import dev.processplatform.run.core.domain.model.Actor;
import dev.processplatform.run.core.domain.model.CausalChain;
import dev.processplatform.run.core.domain.model.CommandContext;
import dev.processplatform.run.core.domain.model.InternalCommands;
import dev.processplatform.run.core.domain.model.Occurrence;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.Revision;
import dev.processplatform.run.core.domain.model.RunFact;
import dev.processplatform.run.core.domain.model.StartOccurrence;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

/**
 * NOTE: um evento da outbox no envelope do ADR 0032, com o autor e a causa do
 * próprio fato, na forma de item da lib {@code outbox}: a mensagem que
 * espera publicação leva as chaves do {@code gsi3}, que o publicador tira ao
 * marcar o envio. No registro de mudanças do workspace (ADR 0045), cada fato
 * muda a execução, com o escopo dela: a execução, o cartão e o quadro.
 */
final class OutboxItem {

  static final String ORIGIN = "run";
  static final String RESOURCE_TYPE = "run";
  private static final Messages MESSAGES = Messages
      .withSchemasAndCommands(InternalCommands.TYPES);

  /**
   * NOTE: o item vence pelo TTL da tabela 7 dias depois de gravado, a
   * retenção do registro de mudanças do workspace (ADR 0045).
   */
  static final Duration LIFETIME = Duration.ofDays(7);

  private OutboxItem() {
  }

  /**
   * WHY: o id é determinístico (ADR 0040): a revisão só é gravada uma vez,
   * então serviço, agregado, revisão e posição do fato não se repetem, e a
   * atividade que tenta de novo o mesmo passo gera o mesmo evento.
   */
  static String eventId(WorkspaceId workspace, String aggregateId,
      Revision version, int position) {
    String name = String.join(RunTable.SEPARATOR, ORIGIN, workspace.value(),
        aggregateId, Long.toString(version.value()),
        Integer.toString(position));
    return UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8))
        .toString();
  }

  /** O pedido que causou o fato: o contexto dele e a cadeia de causa. */
  record Lineage(CommandContext context, CausalChain chain) {
  }

  static Map<String, AttributeValue> of(WorkspaceId workspace, RunFact fact,
      String eventId, Revision version, Lineage lineage, Instant now,
      ChangeLog.Entry change) {
    Occurrence occurrence = fact.occurrence();
    CausalChain chain = lineage.chain();
    OutboxEvent event = new OutboxEvent(eventId, fact.type(),
        occurrence.workspaceId(), occurrence.aggregateId(), version.value(),
        occurrence.actor(), lineage.context().correlationId(),
        occurrence.cause(), ORIGIN, occurrence.occurredAt(),
        EventBodies.of(fact), chain.depth(), chain.automationId());
    return dev.processplatform.outbox.OutboxItem.of(workspace.value(), event,
        now,
        now.plus(LIFETIME), MESSAGES, change);
  }

  /**
   * O comando interno de migração (sem esquema): a mesma forma do fato, com a
   * correlação e a cadeia do pedido, e a entrada do registro de mudanças que a
   * migração toca. O id é determinístico pelo tipo e pelo agregado, então a
   * mesma gravação repetida gera o mesmo evento.
   * WHY: o comando de uma pessoa não tem evento que o cause, e a causação
   * vazia faz o leitor da outbox recusar o item; a chave do pedido identifica
   * a causa.
   */
  static Map<String, AttributeValue> command(WorkspaceId workspace, String type,
      String aggregateId, String body, CommandContext context, Instant now,
      ChangeLog.Entry change) {
    String eventId = commandId(workspace, type, aggregateId);
    OutboxEvent event = new OutboxEvent(eventId, type, workspace.value(),
        aggregateId, 0, context.actor().value(), context.correlationId(),
        context.key().value(),
        ORIGIN, now.toString(), body, context.chain().depth(),
        context.chain().automationId());
    return dev.processplatform.outbox.OutboxItem.of(workspace.value(), event,
        now,
        now.plus(LIFETIME), MESSAGES, change);
  }

  /**
   * O pedido do cartão da ocorrência de um Início por evento, um por execução
   * pedida. O autor é o sistema, a causa é a ocorrência e o instante é o que
   * ela marcou.
   *
   * <p>
   * NOTE: a revisão é 1 porque a execução ainda não existe. O registro de
   * mudanças cita só o quadro, porque uma leitura da execução não a acharia.
   */
  static Map<String, AttributeValue> cardRequest(StartOccurrence occurrence,
      String body, String correlationId, Instant now) {
    WorkspaceId workspace = occurrence.binding().workspace();
    String run = occurrence.run().value();
    OutboxEvent event = new OutboxEvent(
        commandId(workspace, DynamoStartOccurrences.CARD_REQUESTED, run),
        DynamoStartOccurrences.CARD_REQUESTED, workspace.value(), run,
        Revision.unsaved().next().value(), Actor.system().value(),
        correlationId,
        occurrence.id(), ORIGIN, occurrence.at().toString(), body,
        occurrence.chain().depth(), occurrence.chain().automationId());
    return dev.processplatform.outbox.OutboxItem.of(workspace.value(), event,
        now, now.plus(LIFETIME), MESSAGES, new ChangeLog.Entry(RESOURCE_TYPE,
            ChangeLog.Scope.NONE
                .withBoard(occurrence.binding().board().value())));
  }

  private static String commandId(WorkspaceId workspace, String type,
      String aggregateId) {
    return UUID.nameUUIDFromBytes(String.join(RunTable.SEPARATOR, ORIGIN,
        workspace.value(), type, aggregateId).getBytes(StandardCharsets.UTF_8))
        .toString();
  }

  /** O que cada fato da execução muda no registro de mudanças. */
  static ChangeLog.Entry changeOf(ProcessRun run) {
    return new ChangeLog.Entry(RESOURCE_TYPE,
        ChangeLog.Scope.NONE.withRun(run.id().value())
            .withCard(run.card().value()).withBoard(run.board().value()));
  }
}
