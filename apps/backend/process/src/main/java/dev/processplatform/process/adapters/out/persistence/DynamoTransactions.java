package dev.processplatform.process.adapters.out.persistence;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Supplier;

import dev.processplatform.idempotency.Receipt;
import dev.processplatform.process.core.ProcessError;
import dev.processplatform.process.core.domain.model.CommandContext;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItemsRequest;
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException;

/**
 * NOTE: o ponto único que completa a transação de um comando (ADR 0032).
 * Depois dos itens do agregado vem o recibo da chave de idempotência, com a
 * condição de ainda não existir. Quando a condição do recibo é a que falha,
 * outro pedido com a mesma chave gravou antes: o mesmo pedido recebe o recibo
 * dele, e um pedido diferente, {@code idempotency_key_reused}. A recusa dos
 * itens do agregado é traduzida por {@code refusal}. A disputa em curso pelo
 * próprio recibo (o mesmo pedido ao mesmo tempo) é {@code conflict}.
 */
@ApplicationScoped
class DynamoTransactions {

  private static final String KEY_REUSED = "A chave de idempotência já foi"
      + " usada em outro pedido.";
  private static final String DISPUTED = "Outro pedido mudava os mesmos dados"
      + " ao mesmo tempo. Recarregue e tente de novo.";
  private static final String DISPUTED_WITHOUT_REVISION = "Outro pedido mudava"
      + " os mesmos dados ao mesmo tempo. Tente de novo.";
  private static final String RUNNING = "O mesmo pedido ainda está em"
      + " andamento. Tente de novo.";
  private static final String REPEATED = "Este pedido já foi gravado.";

  private final DynamoDbAsyncClient dynamo;
  private final DynamoReceipts receipts;

  DynamoTransactions(DynamoDbAsyncClient dynamo, DynamoReceipts receipts) {
    this.dynamo = dynamo;
    this.receipts = receipts;
  }

  Uni<Void> write(List<TransactWriteItem> actions,
      Function<TransactionCanceledException, Throwable> refusal) {
    return send(actions).onFailure(TransactionCanceledException.class)
        .transform(canceled -> disputedOr(canceled, refusal,
            DynamoTransactions::staleRead));
  }

  /**
   * Emite {@code null} quando esta transação gravou, ou o recibo de quem
   * gravou antes com a mesma chave e o mesmo pedido.
   */
  Uni<Receipt> writeWithReceipt(List<TransactWriteItem> aggregate,
      TransactWriteItem receipt, WorkspaceId workspace,
      CommandContext context,
      Function<TransactionCanceledException, Throwable> refusal) {
    return commit(aggregate, receipt, workspace, context, refusal,
        DynamoTransactions::staleRead);
  }

  /**
   * Como {@code writeWithReceipt}, para o pedido sem revisão ({@code If-Match}):
   * a disputa é {@code conflict}, porque não há o que recarregar.
   */
  Uni<Receipt> writeWithReceiptWithoutRevision(
      List<TransactWriteItem> aggregate, TransactWriteItem receipt,
      WorkspaceId workspace, CommandContext context,
      Function<TransactionCanceledException, Throwable> refusal) {
    return commit(aggregate, receipt, workspace, context, refusal,
        DynamoTransactions::busy);
  }

  private Uni<Receipt> commit(List<TransactWriteItem> aggregate,
      TransactWriteItem receipt, WorkspaceId workspace, CommandContext context,
      Function<TransactionCanceledException, Throwable> refusal,
      Supplier<Throwable> dispute) {
    List<TransactWriteItem> actions = new ArrayList<>(aggregate);
    int receiptAction = actions.size();
    actions.add(receipt);
    return send(actions).<Receipt>map(done -> null)
        .onFailure(TransactionCanceledException.class)
        .recoverWithUni(canceled -> settle(canceled, receiptAction, workspace,
            context, refusal, dispute));
  }

  /**
   * Grava os itens do agregado com o recibo da imagem {@code image}. Falha com
   * {@code conflict} quando outro pedido igual gravou antes: quem chama relê o
   * recibo e responde com o resultado dele.
   */
  Uni<Void> writeOnce(List<TransactWriteItem> aggregate,
      Map<String, AttributeValue> image, WorkspaceId workspace,
      CommandContext context,
      Function<TransactionCanceledException, Throwable> refusal) {
    return once(writeWithReceipt(aggregate,
        receipts.item(workspace, context, image), workspace, context, refusal));
  }

  /** Como {@code writeOnce}, para o pedido sem revisão ({@code If-Match}). */
  Uni<Void> writeOnceWithoutRevision(List<TransactWriteItem> aggregate,
      Map<String, AttributeValue> image, WorkspaceId workspace,
      CommandContext context,
      Function<TransactionCanceledException, Throwable> refusal) {
    return once(writeWithReceiptWithoutRevision(aggregate,
        receipts.item(workspace, context, image), workspace, context, refusal));
  }

  private static Uni<Void> once(Uni<Receipt> written) {
    return written.flatMap(winner -> winner == null
        ? Uni.createFrom().voidItem()
        : Uni.createFrom().<Void>failure(ProcessError.conflict(REPEATED)));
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
      Function<TransactionCanceledException, Throwable> refusal,
      Supplier<Throwable> dispute) {
    if (!ProcessTable.refusedAt(canceled, receiptAction)) {
      return Uni.createFrom()
          .failure(ProcessTable.disputedAt(canceled, receiptAction)
              ? ProcessError.conflict(RUNNING)
              : disputedOr(canceled, refusal, dispute));
    }
    return receipts.find(context.scope(workspace))
        .map(found -> sameRequest(found, context, canceled));
  }

  private static Receipt sameRequest(Receipt found, CommandContext context,
      TransactionCanceledException canceled) {
    if (found == null) {
      throw canceled;
    }
    if (!found.requestHash().equals(context.requestHash())
        && !found.requestHash().equals(context.pathHash())) {
      throw ProcessError.idempotencyKeyReused(KEY_REUSED);
    }
    return found;
  }

  private static Throwable disputedOr(TransactionCanceledException canceled,
      Function<TransactionCanceledException, Throwable> refusal,
      Supplier<Throwable> dispute) {
    if (ProcessTable.disputed(canceled)) {
      return dispute.get();
    }
    return refusal.apply(canceled);
  }

  private static Throwable staleRead() {
    return ProcessError.preconditionFailed(DISPUTED);
  }

  private static Throwable busy() {
    return ProcessError.conflict(DISPUTED_WITHOUT_REVISION);
  }
}
