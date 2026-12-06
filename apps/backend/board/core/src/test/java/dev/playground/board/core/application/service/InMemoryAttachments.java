package dev.playground.board.core.application.service;

import dev.playground.board.core.BoardError;
import dev.playground.board.core.domain.model.Attachment;
import dev.playground.board.core.domain.model.AttachmentId;
import dev.playground.board.core.domain.model.Card;
import dev.playground.board.core.domain.model.CardId;
import dev.playground.board.core.domain.model.Change;
import dev.playground.board.core.domain.model.CommandContext;
import dev.playground.board.core.domain.model.WorkspaceId;
import dev.playground.board.core.domain.port.out.Attachments;
import io.smallrye.mutiny.Uni;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Segue o contrato da porta: grava o cartão, conferindo a revisão lida, e o
 * anexo juntos; a lista sai do mais antigo ao mais recente, e a saída do que
 * já saiu responde {@code not_found}.
 */
class InMemoryAttachments implements Attachments {

  private static final Comparator<Attachment> BY_ADDITION = Comparator
      .comparing(Attachment::addedAt)
      .thenComparing(attachment -> attachment.id().value());

  private final InMemoryCards cards;
  private final FactLog log;
  private final Map<WorkspaceId, Map<AttachmentId, Attachment>> stored = new LinkedHashMap<>();
  private Runnable interference = () -> {
  };
  private Attachment earlierAnswer;

  InMemoryAttachments(InMemoryCards cards, FactLog log) {
    this.cards = cards;
    this.log = log;
  }

  void put(WorkspaceId workspace, Attachment attachment) {
    of(workspace).put(attachment.id(), attachment);
  }

  Attachment get(WorkspaceId workspace, AttachmentId id) {
    return of(workspace).get(id);
  }

  /** Outro pedido que grava logo antes de cada escrita. */
  void interfere(Runnable change) {
    interference = change;
  }

  /** Outro pedido com a mesma chave gravou antes este anexo. */
  void answerWith(Attachment earlier) {
    earlierAnswer = earlier;
  }

  @Override
  public Uni<Attachment> find(WorkspaceId workspace, CardId card,
      AttachmentId id) {
    return Uni.createFrom().item(() -> {
      Attachment attachment = of(workspace).get(id);
      return attachment != null && attachment.card().equals(card)
          ? attachment
          : null;
    });
  }

  @Override
  public Uni<List<Attachment>> list(WorkspaceId workspace, CardId card) {
    return Uni.createFrom().item(() -> {
      List<Attachment> ordered = new ArrayList<>();
      for (Attachment attachment : of(workspace).values()) {
        if (attachment.card().equals(card)) {
          ordered.add(attachment);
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
      log.record(change.facts(), context);
      return earlierAnswer == null ? attachment : earlierAnswer;
    });
  }

  @Override
  public Uni<Void> remove(WorkspaceId workspace, Change<Card> change,
      Attachment attachment, CommandContext context) {
    return Uni.createFrom().item(() -> {
      if (!of(workspace).containsKey(attachment.id())) {
        throw BoardError.notFound("Anexo não encontrado");
      }
      saveCard(workspace, change);
      of(workspace).remove(attachment.id());
      log.record(change.facts(), context);
      return null;
    });
  }

  private void saveCard(WorkspaceId workspace, Change<Card> change) {
    interference.run();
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

  private Map<AttachmentId, Attachment> of(WorkspaceId workspace) {
    return stored.computeIfAbsent(workspace, key -> new LinkedHashMap<>());
  }
}
