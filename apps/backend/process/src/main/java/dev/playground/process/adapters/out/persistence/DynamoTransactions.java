package dev.playground.process.adapters.out.persistence;

import dev.playground.process.core.ProcessError;
import dev.playground.process.core.domain.model.CommandContext;
import dev.playground.process.core.domain.model.WorkspaceId;
import dev.playground.process.core.domain.port.out.Receipt;
import dev.playground.process.core.domain.port.out.Receipts;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItemsRequest;
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException;

/**
 * NOTE: o ponto único que completa a transação de um comando (ADR 0032).
 * Depois dos itens do agregado vem o recibo da chave de idempotência, com a
 * condição de ainda não existir. Quando a condição do recibo é a que falha,
 * outro pedido com a mesma chave gravou antes: o mesmo pedido recebe o recibo
 * dele, e um pedido diferente, {@code idempotency_key_reused}. A recusa dos
 * itens do agregado é traduzida por {@code refusal}.
 */
@ApplicationScoped
class DynamoTransactions {

  private static final String KEY_REUSED = "A chave de idempotência já foi"
      + " usada em outro pedido.";
  private static final String DISPUTED = "Outro pedido mudava os mesmos dados"
      + " ao mesmo tempo. Recarregue e tente de novo.";

  private final DynamoDbAsyncClient dynamo;
  private final Receipts receipts;

  DynamoTransactions(DynamoDbAsyncClient dynamo, Receipts receipts) {
    this.dynamo = dynamo;
    this.receipts = receipts;
  }

  Uni<Void> write(List<TransactWriteItem> actions,
      Function<TransactionCanceledException, Throwable> refusal) {
    return send(actions).onFailure(TransactionCanceledException.class)
        .transform(failure -> disputedOr(
            (TransactionCanceledException) failure, refusal));
  }

  /**
   * Emite {@code null} quando esta transação gravou, ou o recibo de quem
   * gravou antes com a mesma chave e o mesmo pedido.
   */
  Uni<Receipt> writeWithReceipt(List<TransactWriteItem> aggregate,
      TransactWriteItem receipt, WorkspaceId workspace,
      CommandContext context,
      Function<TransactionCanceledException, Throwable> refusal) {
    List<TransactWriteItem> actions = new ArrayList<>(aggregate);
    int receiptAction = actions.size();
    actions.add(receipt);
    return send(actions).<Receipt>map(done -> null)
        .onFailure(TransactionCanceledException.class)
        .recoverWithUni(failure -> settle(
            (TransactionCanceledException) failure, receiptAction, workspace,
            context, refusal));
  }

  private Uni<Void> send(List<TransactWriteItem> actions) {
    TransactWriteItemsRequest request = TransactWriteItemsRequest.builder()
        .transactItems(actions).build();
    return Uni.createFrom()
        .completionStage(() -> dynamo.transactWriteItems(request))
        .replaceWithVoid();
  }

  private Uni<Receipt> settle(TransactionCanceledException canceled,
      int receiptAction, WorkspaceId workspace, CommandContext context,
      Function<TransactionCanceledException, Throwable> refusal) {
    if (!ProcessTable.refusedAt(canceled, receiptAction)) {
      return Uni.createFrom().failure(disputedOr(canceled, refusal));
    }
    return receipts.find(workspace, context.actor(), context.key())
        .map(found -> sameRequest(found, context, canceled));
  }

  private static Receipt sameRequest(Receipt found, CommandContext context,
      TransactionCanceledException canceled) {
    if (found == null) {
      throw canceled;
    }
    if (!found.answers(context.requestHash())) {
      throw ProcessError.idempotencyKeyReused(KEY_REUSED);
    }
    return found;
  }

  private static Throwable disputedOr(TransactionCanceledException canceled,
      Function<TransactionCanceledException, Throwable> refusal) {
    if (ProcessTable.disputed(canceled)) {
      return ProcessError.preconditionFailed(DISPUTED);
    }
    return refusal.apply(canceled);
  }
}
