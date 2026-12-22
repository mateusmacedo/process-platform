package dev.processplatform.board.adapters.in.rest;

import java.util.List;
import java.util.Map;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

import dev.processplatform.board.core.application.service.CardView;
import dev.processplatform.board.core.domain.model.Archival;
import dev.processplatform.board.core.domain.model.CapacityWait;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardDue;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.CardTypeId;
import dev.processplatform.board.core.domain.model.ChecklistItem;
import dev.processplatform.board.core.domain.model.IdempotencyKey;
import dev.processplatform.board.core.domain.model.LabelId;
import dev.processplatform.board.core.domain.model.PersonId;

/**
 * NOTE: {@code code} é o código do cartão pelo prefixo atual do quadro
 * ({@code QD-12}); sem descrição, {@code description} é texto vazio. Sem tipo
 * do catálogo, {@code typeId} é {@code null}; {@code fields} traz os valores
 * dos campos do tipo, pelo nome, e o campo sem valor fica fora.
 * {@code labelIds} são as etiquetas do catálogo do quadro, na ordem em que
 * entraram no cartão; sem prazo, {@code dueDate} é {@code null} e
 * {@code dueDone}, {@code false}. Sem responsável, {@code assigneeId} é
 * {@code null}; com ele, é o ID interno da pessoa, que pode já ter saído do
 * workspace. {@code attachmentCount} conta os anexos,
 * listados em {@code .../attachments}. Sem pai, {@code parentId} é
 * {@code null}; {@code blockedBy} são os cartões que bloqueiam este, na ordem
 * em que entraram; {@code relatedCardIds} são os cartões de outros quadros
 * relacionados a este, na ordem em que entraram, com o resumo de cada um em
 * {@code .../relations}; e {@code children} conta os filhos diretos e os que
 * estão
 * na coluna de conclusão do quadro. Nas colunas, {@code archived} é
 * {@code null}; arquivado, traz quando e com qual cartão ele saiu.
 * {@code runId} é a execução principal reservada no cartão, ou {@code null};
 * {@code startPending} é verdadeiro só na resposta do pedido que a reservou e
 * gravou o pedido de início, que o {@code run} ainda vai atender.
 * {@code delegatedTaskId} é a tarefa do processo de outro cartão que este
 * cartão filho executa, por delegação, ou {@code null}; arquivado, o cartão
 * perde o elo. {@code capacityWait} é a espera do cartão por vaga na coluna
 * de um marco (ADR 0042), ou {@code null}. {@code revision} é a mesma do
 * {@code ETag} que o cartão devolve ao ser lido, criado ou alterado.
 */
public record CardResponse(String id, String boardId, String columnId,
    long number, String code, String title, String description,
    @Schema(nullable = true) String typeId, Map<String, Object> fields,
    List<String> labelIds,
    @Schema(nullable = true) String dueDate, boolean dueDone,
    List<ChecklistItemResponse> checklist,
    @Schema(nullable = true) String assigneeId, int attachmentCount,
    @Schema(nullable = true) String parentId,
    List<String> blockedBy,
    List<String> relatedCardIds, ChildrenResponse children,
    @Schema(nullable = true) ArchivedResponse archived,
    @Schema(nullable = true) String runId, boolean startPending,
    @Schema(nullable = true) String delegatedTaskId,
    @Schema(nullable = true) CapacityWaitResponse capacityWait,
    long revision) {

  /**
   * Os filhos diretos do cartão: todos e os que estão na coluna de conclusão
   * do quadro (nenhum, sem ela).
   */
  public record ChildrenResponse(int total, int done) {
  }

  /**
   * O arquivamento do cartão: o instante, em ISO-8601, e o cartão que foi
   * arquivado e o levou junto, que é ele mesmo quando foi ele.
   */
  public record ArchivedResponse(String at, String rootId) {

    static ArchivedResponse of(Archival archival) {
      return new ArchivedResponse(archival.at().toString(),
          archival.root().value());
    }
  }

  /**
   * A espera por vaga: a coluna e o marco, a execução que o pediu, a
   * chegada na fila e o prazo, em ISO-8601, e o estado ({@code waiting} na
   * fila; {@code expired}, fora dela, até a nova tentativa).
   */
  public record CapacityWaitResponse(String columnId, String milestone,
      String runId, String since, String deadline,
      @Schema(enumeration = {
          "waiting", "expired"}) String state) {

    static CapacityWaitResponse of(CapacityWait wait) {
      return new CapacityWaitResponse(wait.column().value(), wait.milestone(),
          wait.run().value(), wait.since().toString(),
          wait.deadline().toString(), wait.state().value());
    }
  }

  /** Item do checklist, na ordem em que entrou. */
  public record ChecklistItemResponse(String id, String text, boolean done) {

    static ChecklistItemResponse of(ChecklistItem item) {
      return new ChecklistItemResponse(item.id().value(), item.text(),
          item.done());
    }
  }

  static CardResponse of(CardView view) {
    return of(view, false);
  }

  /**
   * O cartão na resposta do pedido de {@code idempotencyKey}, que diz se foi
   * ele quem reservou a execução.
   */
  static CardResponse of(CardView view, String idempotencyKey) {
    boolean reservedHere = view.card().run().map(
        run -> run.requestKey().equals(new IdempotencyKey(idempotencyKey)))
        .orElse(false);
    return of(view, reservedHere);
  }

  private static CardResponse of(CardView view, boolean startPending) {
    Card card = view.card();
    return new CardResponse(card.id().value(), card.board().value(),
        card.column().value(), card.number(), view.code(), card.title(),
        card.description(), card.type().map(CardTypeId::value).orElse(null),
        card.fields().values(),
        view.labels().stream().map(LabelId::value).toList(),
        card.due().map(due -> due.date().toString()).orElse(null),
        card.due().filter(CardDue::done).isPresent(),
        card.checklist().items().stream().map(ChecklistItemResponse::of)
            .toList(),
        card.assignee().map(PersonId::value).orElse(null), card.attachments(),
        card.parent().map(CardId::value).orElse(null),
        card.blockers().stream().map(CardId::value).toList(),
        card.relations().stream().map(CardId::value).toList(),
        new ChildrenResponse(card.children().total(), view.doneChildren()),
        card.archival().map(ArchivedResponse::of).orElse(null),
        card.run().map(run -> run.run().value()).orElse(null), startPending,
        card.delegation().map(delegation -> delegation.task().value())
            .orElse(null),
        card.capacityWait().map(CapacityWaitResponse::of).orElse(null),
        card.revision().value());
  }
}
