package dev.processplatform.board.adapters.in.rest;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

import com.fasterxml.jackson.annotation.JsonInclude;

import dev.processplatform.board.core.domain.model.ChangeScope;
import dev.processplatform.board.core.domain.model.ResourceChange;

/**
 * NOTE: uma mudança do registro: {@code resource} é o recurso que o fato
 * mudou (o agregado dele), com a revisão que ganhou; {@code scope}, os ids
 * que o fato conhece, para saber em que tela a mudança aparece (o que ele
 * não conhece fica fora); {@code type}, o tipo do fato ({@code card.moved.v1});
 * e {@code occurredAt}, o instante em ISO-8601.
 */
public record ChangeEntryResponse(Resource resource, Scope scope, String type,
    @Schema(format = "date-time") String occurredAt) {

  static ChangeEntryResponse of(ResourceChange change) {
    ChangeScope scope = change.scope();
    return new ChangeEntryResponse(
        new Resource(change.resourceType(), change.resourceId(),
            change.revision()),
        new Scope(scope.boardId().orElse(null), scope.cardId().orElse(null),
            scope.runId().orElse(null), scope.taskId().orElse(null)),
        change.type(), change.occurredAt().toString());
  }

  /** O recurso que mudou e a revisão que ele ganhou. */
  @Schema(name = "ChangeResource")
  public record Resource(@Schema(enumeration = {
      "board", "column", "card"}) String type,
      String id, long revision) {
  }

  /** Os ids que o fato conhece; o ausente fica fora. */
  @Schema(name = "ChangeScope")
  @JsonInclude(JsonInclude.Include.NON_NULL)
  public record Scope(String boardId, String cardId, String runId,
      String taskId) {
  }
}
