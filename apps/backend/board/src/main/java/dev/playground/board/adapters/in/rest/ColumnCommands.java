package dev.playground.board.adapters.in.rest;

import dev.playground.board.persistence.Outcome;
import dev.playground.board.persistence.Receipt;
import dev.playground.board.core.application.service.ColumnTarget;
import dev.playground.board.core.domain.model.BoardId;
import dev.playground.board.core.domain.model.BoardPermission;
import dev.playground.board.core.domain.model.Column;
import dev.playground.board.core.domain.model.ColumnId;
import dev.playground.board.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import java.util.function.Function;
import org.jboss.resteasy.reactive.RestResponse;

/**
 * Os comandos de política da coluna (lugar, limite, trava e visibilidade): o
 * {@code If-Match} opcional vira o alvo do comando. A resposta de cada comando
 * da coluna sai daqui: a coluna com a revisão nova, ou a do recibo, na
 * repetição da chave.
 */
@ApplicationScoped
public class ColumnCommands {

  private final Commands commands;

  ColumnCommands(Commands commands) {
    this.commands = commands;
  }

  /** A coluna que o comando de política endereça, com o If-Match opcional. */
  record Addressed(String workspaceId, String boardId,
      String columnId, String ifMatch) {
  }

  Uni<RestResponse<ColumnResponse>> run(Addressed addressed,
      BoardPermission required, String idempotencyKey,
      Function<ColumnTarget, Uni<Column>> intention) {
    return commands.run(addressed.workspaceId(), required, idempotencyKey,
        command -> intention
            .apply(new ColumnTarget(new WorkspaceId(addressed.workspaceId()),
                new BoardId(addressed.boardId()),
                new ColumnId(addressed.columnId()),
                Revisions.fromOptionalIfMatch(addressed.ifMatch()), command))
            .map(column -> reply(Outcome.CHANGED, column)),
        ColumnCommands::replay);
  }

  static Uni<RestResponse<ColumnResponse>> replay(Receipt receipt) {
    return Uni.createFrom()
        .item(reply(receipt.outcome(), receipt.result(Column.class)));
  }

  static RestResponse<ColumnResponse> reply(Outcome outcome,
      Column column) {
    RestResponse.Status status = outcome == Outcome.CREATED
        ? RestResponse.Status.CREATED
        : RestResponse.Status.OK;
    return RestResponse.ResponseBuilder
        .create(status, ColumnResponse.of(column))
        .tag(Revisions.toEtag(column.revision())).build();
  }
}
