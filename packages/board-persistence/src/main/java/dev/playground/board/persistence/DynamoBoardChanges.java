package dev.playground.board.persistence;

import dev.playground.board.core.domain.model.ChangeCursor;
import dev.playground.board.core.domain.model.ChangeScope;
import dev.playground.board.core.domain.model.ResourceChange;
import dev.playground.board.core.domain.model.WorkspaceId;
import dev.playground.board.core.domain.port.out.Changes;
import dev.playground.outbox.ChangeLog;
import dev.playground.outbox.ChangeLogReader;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;

/**
 * NOTE: lê o registro de mudanças do workspace no índice que a lib
 * {@code outbox} mantém nos itens da outbox da tabela (ADR 0045); a posição
 * do cursor é a da chave do índice.
 */
@ApplicationScoped
public class DynamoBoardChanges implements Changes {

  private final ChangeLogReader reader;

  public DynamoBoardChanges(DynamoDbAsyncClient dynamo, TableName tableName,
      Clock clock) {
    this.reader = new ChangeLogReader(dynamo, tableName.value(), clock);
  }

  @Override
  public Uni<Page> after(WorkspaceId workspace, ChangeCursor after,
      Instant until, int limit) {
    ChangeLog.Position position = new ChangeLog.Position(after.at(),
        after.eventId());
    return reader.after(workspace.value(), position, until, limit)
        .map(DynamoBoardChanges::pageOf);
  }

  private static Page pageOf(ChangeLogReader.Page page) {
    List<ResourceChange> changes = new ArrayList<>();
    for (ChangeLogReader.Change change : page.changes()) {
      changes.add(changeOf(change));
    }
    return new Page(changes,
        page.last().map(last -> new ChangeCursor(last.at(), last.eventId())),
        page.hasMore());
  }

  private static ResourceChange changeOf(ChangeLogReader.Change change) {
    ChangeLog.Scope scope = change.scope();
    return new ResourceChange(change.resourceType(), change.aggregateId(),
        change.aggregateVersion(), new ChangeScope(scope.boardId(),
            scope.cardId(), scope.runId(), scope.taskId()),
        change.type(), change.occurredAt());
  }
}
