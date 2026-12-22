package dev.processplatform.board.persistence;

import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.domain.model.ChangeScope;
import dev.processplatform.board.core.domain.model.ResourceChange;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.port.out.Changes;
import dev.processplatform.outbox.ChangeFeed;
import dev.processplatform.outbox.ChangeLog;
import dev.processplatform.outbox.ChangeLogReader;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;

/**
 * NOTE: lê o registro de mudanças do workspace no índice que a lib
 * {@code outbox} mantém nos itens da outbox da tabela (ADR 0045), com as
 * regras do {@link ChangeFeed} (o cursor opaco, a página, a margem e a
 * retenção); o cursor recusado sai como o erro do núcleo.
 */
@ApplicationScoped
public class DynamoBoardChanges implements Changes {

  private static final ChangeFeed.Refusals REFUSALS = new ChangeFeed.Refusals(
      BoardError::invalidInput, BoardError::changesCursorExpired);

  private final ChangeFeed feed;

  @Inject
  public DynamoBoardChanges(DynamoDbAsyncClient dynamo, TableName tableName,
      Clock clock) {
    this(new ChangeLogReader(dynamo, tableName.value(), clock), clock);
  }

  /**
   * NOTE: a fonte do registro é o índice da tabela; o teste da API troca por
   * uma em memória e mantém as regras.
   */
  public DynamoBoardChanges(ChangeFeed.Source log, Clock clock) {
    this.feed = new ChangeFeed(log, clock, REFUSALS);
  }

  @Override
  public Uni<Page> after(WorkspaceId workspace, Optional<String> after) {
    return feed.read(workspace.value(), after)
        .map(DynamoBoardChanges::pageOf);
  }

  private static Page pageOf(ChangeFeed.Page page) {
    List<ResourceChange> changes = new ArrayList<>();
    for (ChangeLogReader.Change change : page.changes()) {
      changes.add(changeOf(change));
    }
    return new Page(changes, page.cursor(), page.hasMore());
  }

  private static ResourceChange changeOf(ChangeLogReader.Change change) {
    ChangeLog.Scope scope = change.scope();
    return new ResourceChange(change.resourceType(), change.aggregateId(),
        change.aggregateVersion(), new ChangeScope(scope.boardId(),
            scope.cardId(), scope.runId(), scope.taskId()),
        change.type(), change.occurredAt());
  }
}
