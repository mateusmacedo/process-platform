package dev.processplatform.board.persistence;

import static dev.processplatform.board.persistence.CardActions.image;
import static dev.processplatform.board.persistence.CardActions.refusedAmong;
import static dev.processplatform.board.persistence.CardActions.revised;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.CardMove;
import dev.processplatform.board.core.domain.model.CardTreeCopy;
import dev.processplatform.board.core.domain.model.CardTreeShift;
import dev.processplatform.board.core.domain.model.CardTypeId;
import dev.processplatform.board.core.domain.model.Change;
import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.model.DomainFact;
import dev.processplatform.board.core.domain.model.RelationChange;
import dev.processplatform.board.core.domain.model.Revision;
import dev.processplatform.board.core.domain.model.TaskId;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.model.WriteDispute;
import dev.processplatform.board.core.domain.port.out.Cards;
import dev.processplatform.board.core.domain.port.out.WriteDisputes;
import dev.processplatform.outbox.WriteDisputeLines;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbEnhancedAsyncClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;

/**
 * NOTE: toda gravação passa pelo {@link CommandRecords}, que junta à transação
 * o recibo, a outbox e o histórico do cartão. As leituras ficam em
 * {@link CardReads}, e as gravações do pai, da relação e da árvore, em
 * {@link CardLinkWrites} e {@link CardTreeWrites}.
 */
@ApplicationScoped
public class DynamoCards implements Cards {

  private static final String CARD_CHANGED = "O cartão mudou desde a última"
      + " leitura. Recarregue e tente de novo.";
  private static final String BOARD_CHANGED = "O quadro, a coluna ou o pai"
      + " mudaram desde a leitura.";
  private static final String TYPE_CHANGED = "O cartão ou o tipo mudaram"
      + " desde a última leitura. Recarregue e tente de novo.";
  private static final String MOVE_CHANGED = "O cartão, as colunas ou os"
      + " vizinhos mudaram desde a leitura.";

  private final CardActions actions;
  private final CommandRecords records;
  private final CardReads reads;
  private final CardLinkWrites links;
  private final CardTreeWrites trees;
  private final WriteDisputes disputes;

  @Inject
  public DynamoCards(DynamoDbEnhancedAsyncClient client, TableName tableName,
      CommandRecords records) {
    this(client, tableName, records,
        new LoggedWriteDisputes(WriteDisputeLines.ofThisApplication()));
  }

  DynamoCards(DynamoDbEnhancedAsyncClient client, TableName tableName,
      CommandRecords records, WriteDisputes disputes) {
    this.actions = new CardActions(tableName.value());
    this.records = records;
    this.reads = new CardReads(
        client.table(tableName.value(), CardActions.CARD_SCHEMA),
        client.table(tableName.value(), CardActions.CHILD_SCHEMA),
        client.table(tableName.value(), CardActions.DELEGATION_SCHEMA));
    this.links = new CardLinkWrites(actions, records);
    this.trees = new CardTreeWrites(actions, records);
    this.disputes = disputes;
  }

  @Override
  public void disputeEnded(WriteDispute dispute) {
    disputes.disputeEnded(dispute);
  }

  @Override
  public Uni<Card> find(WorkspaceId workspace, CardId id) {
    return reads.find(workspace, id);
  }

  @Override
  public Uni<CardId> delegatedTo(WorkspaceId workspace, TaskId task) {
    return reads.delegatedTo(workspace, task);
  }

  /**
   * Grava o cartão, que ainda não pode existir; o quadro, numerado
   * ({@link CardActions#numbering}); e a coluna inteira, sobre a revisão lida.
   * O cartão que nasce filho leva junto o pai, com a contagem dos filhos, e o
   * item {@code CHILD#} dele na partição do pai; o filho de uma delegação leva
   * também o índice da tarefa ({@link DelegationItem}), com a condição dele.
   */
  @Override
  public Uni<Card> create(NewCard creation, CommandContext context) {
    WorkspaceId workspace = creation.board().workspace();
    Card card = creation.card().state();
    Revision cardStored = card.revision().next();
    Map<String, AttributeValue> image = image(workspace, card, cardStored);
    List<TransactWriteItem> writes = new ArrayList<>(List.of(
        actions.fresh(image),
        actions.numbering(creation.board(), card.number(), 1),
        actions.columnOverRevision(workspace, creation.column())));
    List<DomainFact> facts = new ArrayList<>(creation.card().facts());
    Map<String, Revision> versions = new HashMap<>();
    creation.parent().ifPresent(parent -> {
      Card counted = parent.state();
      writes.add(actions.overRevision(workspace, counted));
      writes.add(actions.childLink(workspace, counted.id(), card.id()));
      facts.addAll(parent.facts());
      versions.put(counted.id().value(), counted.revision().next());
    });
    creation.claim().ifPresent(claim -> writes
        .add(actions.delegationClaim(workspace, claim, card.id())));
    return records
        .commitWhileOpen(writes,
            new CommandRecords.Written(workspace, context, facts, cardStored,
                Outcome.CREATED, image, versions).on(card.board()),
            canceled -> BoardError.preconditionFailed(BOARD_CHANGED))
        .map(winner -> winner == null
            ? revised(card, cardStored)
            : winner.result(Card.class));
  }

  /** Grava o cartão inteiro, sobre a revisão lida. */
  @Override
  public Uni<Card> save(WorkspaceId workspace, Change<Card> change,
      CommandContext context) {
    Card card = change.state();
    Revision stored = card.revision().next();
    Map<String, AttributeValue> image = image(workspace, card, stored);
    return records
        .commit(List.of(actions.over(image, card)),
            new CommandRecords.Written(workspace, context, change.facts(),
                stored, Outcome.CHANGED, image).on(card.board()),
            canceled -> refusedAmong(canceled, 1, CARD_CHANGED))
        .map(winner -> winner == null
            ? revised(card, stored)
            : winner.result(Card.class));
  }

  @Override
  public Uni<Card> block(WorkspaceId workspace, Change<Card> change,
      List<Card> path, CommandContext context) {
    Card card = change.state();
    Revision stored = card.revision().next();
    Map<String, AttributeValue> image = image(workspace, card, stored);
    List<TransactWriteItem> writes = new ArrayList<>();
    writes.add(actions.over(image, card));
    for (Card read : path) {
      writes.add(actions.unchanged(workspace, read));
    }
    return records
        .commit(writes,
            new CommandRecords.Written(workspace, context, change.facts(),
                stored, Outcome.CHANGED, image).on(card.board()),
            canceled -> refusedAmong(canceled, writes.size(), CARD_CHANGED))
        .map(winner -> winner == null
            ? revised(card, stored)
            : winner.result(Card.class));
  }

  @Override
  public Uni<List<Card>> preceding(WorkspaceId workspace, Card anchor,
      int limit) {
    return reads.preceding(workspace, anchor, limit);
  }

  @Override
  public Uni<List<Card>> following(WorkspaceId workspace, Card anchor,
      int limit) {
    return reads.following(workspace, anchor, limit);
  }

  /**
   * Grava o cartão, as colunas que mudaram, os vizinhos reposicionados e o
   * pai, cada um inteiro e sobre a revisão lida; os bloqueadores conferidos
   * pelo movimento entram só como condição da revisão, sem gravação.
   */
  @Override
  public Uni<Card> move(WorkspaceId workspace, CardMove move,
      CommandContext context) {
    Card card = move.card().state();
    Revision cardStored = card.revision().next();
    Map<String, AttributeValue> image = image(workspace, card, cardStored);
    List<TransactWriteItem> writes = actions.moved(workspace, move, image);
    int moved = writes.size();
    return records
        .commit(writes,
            new CommandRecords.Written(workspace, context, move.card().facts(),
                cardStored, Outcome.CHANGED, image).on(card.board()),
            canceled -> refusedAmong(canceled, moved, MOVE_CHANGED))
        .map(winner -> winner == null
            ? revised(card, cardStored)
            : winner.result(Card.class));
  }

  @Override
  public Uni<Card> retype(WorkspaceId workspace, Change<Card> change,
      Optional<CardTypeId> previous, CommandContext context) {
    Card card = change.state();
    Revision stored = card.revision().next();
    Map<String, AttributeValue> image = image(workspace, card, stored);
    List<TransactWriteItem> writes = new ArrayList<>();
    writes.add(actions.over(image, card));
    if (!previous.equals(card.type())) {
      card.type().ifPresent(type -> writes
          .add(actions.usage(workspace, card.board(), type, 1)));
      previous.ifPresent(type -> writes
          .add(actions.usage(workspace, card.board(), type, -1)));
    }
    int written = writes.size();
    return records
        .commit(writes,
            new CommandRecords.Written(workspace, context, change.facts(),
                stored, Outcome.CHANGED, image).on(card.board()),
            canceled -> refusedAmong(canceled, written, TYPE_CHANGED))
        .map(winner -> winner == null
            ? revised(card, stored)
            : winner.result(Card.class));
  }

  @Override
  public Uni<Card> reparent(WorkspaceId workspace, Change<Card> change,
      Optional<CardId> previous, List<Card> parents, List<Card> path,
      CommandContext context) {
    return links.reparent(workspace, change, previous, parents, path, context);
  }

  @Override
  public Uni<Card> relate(WorkspaceId workspace, RelationChange change,
      CommandContext context) {
    return links.relate(workspace, change, context);
  }

  @Override
  public Uni<List<CardId>> children(WorkspaceId workspace, CardId parent) {
    return reads.children(workspace, parent);
  }

  @Override
  public Uni<Card> shift(WorkspaceId workspace, CardTreeShift shift,
      CommandContext context) {
    return trees.shift(workspace, shift, context);
  }

  @Override
  public Uni<Card> copy(WorkspaceId workspace, CardTreeCopy copy,
      CommandContext context) {
    return trees.copy(workspace, copy, context);
  }

  @Override
  public Uni<Results> archived(WorkspaceId workspace,
      ArchiveListing listing) {
    return reads.archived(workspace, listing);
  }

  @Override
  public Uni<Results> list(WorkspaceId workspace, Listing listing) {
    return reads.list(workspace, listing);
  }
}
