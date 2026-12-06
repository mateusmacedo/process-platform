package dev.playground.board.adapters.out.persistence;

import dev.playground.board.persistence.Outcome;
import dev.playground.board.core.BoardError;
import dev.playground.board.core.domain.model.Attachment;
import dev.playground.board.core.domain.model.AttachmentId;
import dev.playground.board.core.domain.model.Card;
import dev.playground.board.core.domain.model.CardId;
import dev.playground.board.core.domain.model.Change;
import dev.playground.board.core.domain.model.CommandContext;
import dev.playground.board.core.domain.model.WorkspaceId;
import dev.playground.board.core.domain.port.out.Attachments;
import io.quarkus.test.Mock;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Segue o contrato da porta (o cartão, com a revisão conferida, e o anexo
 * gravados juntos; a lista do mais antigo ao mais recente; a saída do que já
 * saiu responde {@code not_found}); a gravação de verdade é testada no
 * adaptador do DynamoDB.
 */
@Mock
@ApplicationScoped
public class InMemoryAttachments implements Attachments {

  private static final Comparator<Attachment> BY_ADDITION = Comparator
      .comparing(Attachment::addedAt)
      .thenComparing(attachment -> attachment.id().value());

  private final Map<String, Attachment> stored = new ConcurrentHashMap<>();
  private final InMemoryCards cards;
  private final InMemoryReceipts receipts;

  InMemoryAttachments(InMemoryCards cards, InMemoryReceipts receipts) {
    this.cards = cards;
    this.receipts = receipts;
  }

  public void clear() {
    stored.clear();
  }

  public void put(WorkspaceId workspace, Attachment attachment) {
    stored.put(key(workspace, attachment.id()), attachment);
  }

  public Attachment get(WorkspaceId workspace, AttachmentId id) {
    return stored.get(key(workspace, id));
  }

  @Override
  public Uni<Attachment> find(WorkspaceId workspace, CardId card,
      AttachmentId id) {
    return Uni.createFrom().item(() -> {
      Attachment attachment = stored.get(key(workspace, id));
      return attachment != null && attachment.card().equals(card)
          ? attachment
          : null;
    });
  }

  @Override
  public Uni<List<Attachment>> list(WorkspaceId workspace, CardId card) {
    return Uni.createFrom().item(() -> {
      List<Attachment> ordered = new ArrayList<>();
      for (Map.Entry<String, Attachment> entry : stored.entrySet()) {
        boolean ofTheCard = entry.getKey().startsWith(workspace.value() + "/")
            && entry.getValue().card().equals(card);
        if (ofTheCard) {
          ordered.add(entry.getValue());
        }
      }
      ordered.sort(BY_ADDITION);
      return ordered;
    });
  }

  @Override
  public Uni<Attachment> add(WorkspaceId workspace, Change<Card> change,
      Attachment attachment, CommandContext context) {
    return Uni.createFrom().item(() -> {
      saveCard(workspace, change);
      put(workspace, attachment);
      receipts.record(workspace, context, Outcome.CREATED, attachment,
          change.facts());
      return attachment;
    });
  }

  @Override
  public Uni<Void> remove(WorkspaceId workspace, Change<Card> change,
      Attachment attachment, CommandContext context) {
    return Uni.createFrom().item(() -> {
      if (stored.remove(key(workspace, attachment.id())) == null) {
        throw BoardError.notFound("Anexo não encontrado");
      }
      saveCard(workspace, change);
      receipts.record(workspace, context, Outcome.DELETED, null,
          change.facts());
      return null;
    });
  }

  private void saveCard(WorkspaceId workspace, Change<Card> change) {
    Card card = change.state();
    Card current = cards.get(workspace, card.id());
    if (current == null || !current.revision().equals(card.revision())) {
      throw BoardError.preconditionFailed("O cartão mudou desde a leitura");
    }
    cards.put(workspace, new Card(card.id(), card.board(), card.column(),
        card.number(), card.position(), card.title(), card.description(),
        card.type(), card.fields(), card.labels(), card.due(),
        card.checklist(), card.assignee(), card.parent(), card.blockers(),
        card.children(), card.attachments(),
        card.revision().next()));
  }

  private static String key(WorkspaceId workspace, AttachmentId id) {
    return workspace.value() + "/" + id.value();
  }
}
