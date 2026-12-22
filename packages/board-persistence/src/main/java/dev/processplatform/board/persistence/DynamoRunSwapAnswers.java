package dev.processplatform.board.persistence;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.CardFact.RunSwapped;
import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.model.DomainFact;
import dev.processplatform.board.core.domain.model.Revision;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.port.out.RunSwapAnswers;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException;

/**
 * A resposta da troca sem gravar o cartão: só o recibo, o fato na outbox e a
 * atividade do cartão, na mesma transação do {@link CommandRecords}.
 */
@ApplicationScoped
public class DynamoRunSwapAnswers implements RunSwapAnswers {

  private final CommandRecords records;

  public DynamoRunSwapAnswers(CommandRecords records) {
    this.records = records;
  }

  @Override
  public Uni<Void> answer(WorkspaceId workspace, RunSwapped answer,
      Revision revision, Optional<BoardId> board, CommandContext context) {
    CommandRecords.Written written = new CommandRecords.Written(workspace,
        context, List.<DomainFact>of(answer), revision, Outcome.EXECUTED,
        Map.of());
    return records.commit(List.of(),
        board.map(written::on).orElse(written),
        (TransactionCanceledException canceled) -> canceled)
        .replaceWithVoid();
  }
}
