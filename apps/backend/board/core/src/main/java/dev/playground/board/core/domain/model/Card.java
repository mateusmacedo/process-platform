package dev.playground.board.core.domain.model;

import dev.playground.board.core.BoardError;
import dev.playground.board.core.domain.model.CardFact.AttachmentAdded;
import dev.playground.board.core.domain.model.CardFact.AttachmentRemoved;
import dev.playground.board.core.domain.model.CardFact.CardChecklistChanged;
import dev.playground.board.core.domain.model.CardFact.CardCreated;
import dev.playground.board.core.domain.model.CardFact.CardDescriptionChanged;
import dev.playground.board.core.domain.model.CardFact.CardDueChanged;
import dev.playground.board.core.domain.model.CardFact.CardDueCleared;
import dev.playground.board.core.domain.model.CardFact.CardDueCompleted;
import dev.playground.board.core.domain.model.CardFact.CardDueReopened;
import dev.playground.board.core.domain.model.CardFact.CardFieldsChanged;
import dev.playground.board.core.domain.model.CardFact.CardLabelsChanged;
import dev.playground.board.core.domain.model.CardFact.CardMoved;
import dev.playground.board.core.domain.model.CardFact.CardRetitled;
import dev.playground.board.core.domain.model.CardFact.CardTypeChanged;
import dev.playground.board.core.domain.model.CardFact.CardTypeCleared;
import dev.playground.board.core.domain.model.CardFact.LabelRef;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Cartão de um quadro, numa coluna e numa posição dela.
 *
 * <p>
 * NOTE: {@code number} é o número do código ({@code QD-12}), dado pelo quadro
 * na criação e nunca reaproveitado. {@code fields} são os valores dos campos
 * do tipo, e o cartão sem tipo não tem valores. {@code labels} são ids do
 * catálogo de etiquetas do quadro, na ordem em que entraram; a etiqueta que
 * o catálogo perdeu continua aqui até a próxima mudança das etiquetas do
 * cartão, e a leitura não a mostra ({@link #labelsIn(BoardLabels)}).
 * {@code attachments} conta os anexos, que ficam fora do cartão: entrar ou
 * sair um anexo muda o cartão, e por isso a revisão dele. Cada mudança devolve
 * o cartão novo e o fato dela; a que não muda nada não tem fato.
 */
public record Card(CardId id, BoardId board, ColumnId column, long number,
    Position position, String title, String description,
    Optional<CardTypeId> type, CardFieldValues fields, List<LabelId> labels,
    Optional<CardDue> due, Checklist checklist, Optional<PersonId> assignee,
    Optional<CardId> parent, int attachments, Revision revision) {

  public static final int TITLE_MAX_LENGTH = 200;
  public static final int DESCRIPTION_MAX_LENGTH = 10_000;
  public static final int ATTACHMENTS_MAX = 50;

  public Card {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(board, "board");
    Objects.requireNonNull(column, "column");
    Objects.requireNonNull(position, "position");
    Objects.requireNonNull(type, "type");
    Objects.requireNonNull(fields, "fields");
    Objects.requireNonNull(due, "due");
    Objects.requireNonNull(checklist, "checklist");
    Objects.requireNonNull(assignee, "assignee");
    Objects.requireNonNull(parent, "parent");
    Objects.requireNonNull(revision, "revision");
    labels = List.copyOf(labels);
    title = Text.required(title, "O título do cartão é obrigatório");
    description = Text.optional(description);
    if (title.length() > TITLE_MAX_LENGTH) {
      throw BoardError.invalidInput("O título do cartão tem no máximo "
          + TITLE_MAX_LENGTH + " caracteres");
    }
    if (description.length() > DESCRIPTION_MAX_LENGTH) {
      throw BoardError.invalidInput("A descrição do cartão tem no máximo "
          + DESCRIPTION_MAX_LENGTH + " caracteres");
    }
    if (number < 1) {
      throw new IllegalArgumentException(
          "o número do cartão precisa ser positivo: " + number);
    }
    if (parent.isPresent() && parent.get().equals(id)) {
      throw BoardError.invalidInput("Um cartão não pode ser pai de si mesmo");
    }
    if (type.isEmpty() && !fields.isEmpty()) {
      throw new IllegalArgumentException(
          "o cartão sem tipo não tem valores de campos: " + id.value());
    }
    if (new HashSet<>(labels).size() != labels.size()) {
      throw new IllegalArgumentException(
          "o cartão não repete etiqueta: " + id.value());
    }
    if (attachments < 0) {
      throw new IllegalArgumentException(
          "a contagem de anexos não é negativa: " + id.value());
    }
  }

  public static Change<Card> create(CardId id, BoardId board,
      ColumnId column, long number, Position position, String title,
      String description, Authorship by) {
    Card created = new Card(id, board, column, number, position, title,
        description, Optional.empty(), CardFieldValues.none(), List.of(),
        Optional.empty(), Checklist.none(), Optional.empty(), Optional.empty(),
        0, Revision.unsaved());
    return Change.of(created, new CardCreated(by.occurrence(id.value()),
        board.value(), column.value(), number, created.title()));
  }

  public Change<Card> retitle(String newTitle, Authorship by) {
    Card retitled = new Card(id, board, column, number, position, newTitle,
        description, type, fields, labels, due, checklist, assignee, parent,
        attachments,
        revision);
    if (retitled.title().equals(title)) {
      return Change.none(this);
    }
    return Change.of(retitled,
        new CardRetitled(by.occurrence(id.value()), retitled.title()));
  }

  /** Troca a descrição; texto em branco deixa o cartão sem ela. */
  public Change<Card> changeDescription(String newDescription, Authorship by) {
    Card described = new Card(id, board, column, number, position, title,
        newDescription, type, fields, labels, due, checklist, assignee, parent,
        attachments,
        revision);
    if (described.description().equals(description)) {
      return Change.none(this);
    }
    return Change.of(described,
        new CardDescriptionChanged(by.occurrence(id.value())));
  }

  /**
   * Leva o cartão à coluna e à posição de destino; a mesma coluna é só uma
   * troca de lugar, e o mesmo lugar não muda nada.
   */
  public Change<Card> moveTo(ColumnId targetColumn, Position targetPosition,
      Authorship by) {
    if (column.equals(targetColumn) && position.equals(targetPosition)) {
      return Change.none(this);
    }
    Card moved = new Card(id, board, targetColumn, number, targetPosition,
        title, description, type, fields, labels, due, checklist, assignee,
        parent, attachments, revision);
    return Change.of(moved, new CardMoved(by.occurrence(id.value()),
        column.value(), targetColumn.value(), targetPosition.value()));
  }

  /**
   * O cartão noutra posição da mesma coluna, sem fato: ele muda de lugar só
   * para abrir espaço a um cartão que entra ao lado.
   */
  public Card shiftedTo(Position newPosition) {
    return new Card(id, board, column, number, newPosition, title, description,
        type, fields, labels, due, checklist, assignee, parent, attachments,
        revision);
  }

  /**
   * Põe o cartão no tipo, com os valores já conferidos contra os campos dele;
   * o mesmo tipo só troca os valores.
   */
  public Change<Card> retype(CardTypeId newType, CardFieldValues values,
      Authorship by) {
    if (type.isPresent() && type.get().equals(newType)) {
      return fill(values, by);
    }
    Card retyped = new Card(id, board, column, number, position, title,
        description, Optional.of(newType), values, labels, due, checklist,
        assignee, parent, attachments, revision);
    return Change.of(retyped,
        new CardTypeChanged(by.occurrence(id.value()), newType.value()));
  }

  /** Volta o cartão ao tipo padrão, sem tipo do catálogo e sem valores. */
  public Change<Card> clearType(Authorship by) {
    if (type.isEmpty()) {
      return Change.none(this);
    }
    Card cleared = new Card(id, board, column, number, position, title,
        description, Optional.empty(), CardFieldValues.none(), labels, due,
        checklist, assignee, parent, attachments, revision);
    return Change.of(cleared,
        new CardTypeCleared(by.occurrence(id.value())));
  }

  /** Troca os valores dos campos, já conferidos contra os campos do tipo. */
  public Change<Card> fill(CardFieldValues values, Authorship by) {
    List<String> changed = values.changedFrom(fields);
    if (changed.isEmpty()) {
      return Change.none(this);
    }
    Card filled = new Card(id, board, column, number, position, title,
        description, type, values, labels, due, checklist, assignee, parent,
        attachments,
        revision);
    return Change.of(filled,
        new CardFieldsChanged(by.occurrence(id.value()), changed));
  }

  /**
   * As etiquetas do cartão que o catálogo do quadro ainda tem, na ordem em
   * que entraram no cartão.
   */
  public List<LabelId> labelsIn(BoardLabels catalog) {
    List<LabelId> kept = new ArrayList<>();
    for (LabelId label : labels) {
      if (catalog.has(label)) {
        kept.add(label);
      }
    }
    return List.copyOf(kept);
  }

  /**
   * Põe no cartão uma etiqueta do catálogo do quadro dele; a que o catálogo
   * não tem é entrada inválida.
   */
  public Change<Card> addLabel(LabelId labelId, BoardLabels catalog,
      Authorship by) {
    Label label = catalog.find(labelId).orElseThrow(() -> BoardError
        .invalidInput("A etiqueta precisa ser do quadro do cartão"));
    List<LabelId> current = labelsIn(catalog);
    if (current.contains(labelId)) {
      return Change.none(this);
    }
    List<LabelId> grown = new ArrayList<>(current);
    grown.add(labelId);
    return Change.of(withLabels(grown),
        new CardLabelsChanged(by.occurrence(id.value()),
            List.of(LabelRef.of(label)), List.of()));
  }

  /** Tira a etiqueta do cartão; a que ele não mostra não muda nada. */
  public Change<Card> removeLabel(LabelId labelId, BoardLabels catalog,
      Authorship by) {
    List<LabelId> current = labelsIn(catalog);
    if (!current.contains(labelId)) {
      return Change.none(this);
    }
    List<LabelId> kept = new ArrayList<>(current);
    kept.remove(labelId);
    return Change.of(withLabels(kept),
        new CardLabelsChanged(by.occurrence(id.value()), List.of(),
            List.of(LabelRef.of(catalog.require(labelId)))));
  }

  /**
   * Põe o prazo na data; trocar a data mantém a marca de prazo cumprido, como
   * no painel.
   */
  public Change<Card> scheduleDue(LocalDate date, Authorship by) {
    if (due.isPresent() && due.get().date().equals(date)) {
      return Change.none(this);
    }
    boolean done = due.isPresent() && due.get().done();
    return Change.of(withDue(Optional.of(new CardDue(date, done))),
        new CardDueChanged(by.occurrence(id.value()), date.toString()));
  }

  /** Tira o prazo e a marca de prazo cumprido. */
  public Change<Card> clearDue(Authorship by) {
    if (due.isEmpty()) {
      return Change.none(this);
    }
    return Change.of(withDue(Optional.empty()),
        new CardDueCleared(by.occurrence(id.value())));
  }

  /** Marca o prazo como cumprido; o cartão sem prazo recusa. */
  public Change<Card> completeDue(Authorship by) {
    if (due.isEmpty()) {
      throw BoardError.conflict("O cartão não tem prazo para cumprir.");
    }
    if (due.get().done()) {
      return Change.none(this);
    }
    return Change.of(withDue(Optional.of(new CardDue(due.get().date(), true))),
        new CardDueCompleted(by.occurrence(id.value())));
  }

  /** Tira a marca de prazo cumprido; sem ela, nada muda. */
  public Change<Card> reopenDue(Authorship by) {
    if (due.isEmpty() || !due.get().done()) {
      return Change.none(this);
    }
    return Change.of(
        withDue(Optional.of(new CardDue(due.get().date(), false))),
        new CardDueReopened(by.occurrence(id.value())));
  }

  /** Acrescenta o item, ainda não feito, no fim do checklist. */
  public Change<Card> addChecklistItem(ChecklistItemId itemId, String text,
      Authorship by) {
    return withChecklist(checklist.with(new ChecklistItem(itemId, text, false)),
        by);
  }

  public Change<Card> checkChecklistItem(ChecklistItemId itemId,
      Authorship by) {
    return markChecklistItem(itemId, true, by);
  }

  public Change<Card> uncheckChecklistItem(ChecklistItemId itemId,
      Authorship by) {
    return markChecklistItem(itemId, false, by);
  }

  public Change<Card> removeChecklistItem(ChecklistItemId itemId,
      Authorship by) {
    checklist.require(itemId);
    return withChecklist(checklist.without(itemId), by);
  }

  public boolean isIn(ColumnId candidate) {
    return column.equals(candidate);
  }

  /** O código do cartão, como {@code QD-12}. */
  public String code(CodePrefix prefix) {
    return prefix.value() + "-" + number;
  }

  private Change<Card> markChecklistItem(ChecklistItemId itemId, boolean done,
      Authorship by) {
    ChecklistItem item = checklist.require(itemId);
    if (item.done() == done) {
      return Change.none(this);
    }
    return withChecklist(
        checklist.replaced(new ChecklistItem(itemId, item.text(), done)), by);
  }

  /**
   * Conta o anexo que entra no cartão; o cartão que já tem
   * {@value #ATTACHMENTS_MAX} anexos recusa com {@code conflict}.
   */
  public Change<Card> attach(Attachment attachment, Authorship by) {
    requireOwn(attachment);
    if (attachments >= ATTACHMENTS_MAX) {
      throw BoardError.conflict(
          "O cartão tem no máximo " + ATTACHMENTS_MAX + " anexos.");
    }
    return Change.of(withAttachments(attachments + 1),
        new AttachmentAdded(by.occurrence(id.value()),
            attachment.id().value(), attachment.name()));
  }

  /** Desconta o anexo que sai do cartão. */
  public Change<Card> detach(Attachment attachment, Authorship by) {
    requireOwn(attachment);
    int remaining = Math.max(attachments - 1, 0);
    return Change.of(withAttachments(remaining),
        new AttachmentRemoved(by.occurrence(id.value()),
            attachment.id().value(), attachment.name()));
  }

  private void requireOwn(Attachment attachment) {
    if (!attachment.card().equals(id)) {
      throw new IllegalArgumentException(
          "o anexo é de outro cartão: " + attachment.id().value());
    }
  }

  private Card withAttachments(int count) {
    return new Card(id, board, column, number, position, title, description,
        type, fields, labels, due, checklist, assignee, parent, count,
        revision);
  }

  private Card withLabels(List<LabelId> changed) {
    return new Card(id, board, column, number, position, title, description,
        type, fields, changed, due, checklist, assignee, parent, attachments,
        revision);
  }

  private Card withDue(Optional<CardDue> changed) {
    return new Card(id, board, column, number, position, title, description,
        type, fields, labels, changed, checklist, assignee, parent, attachments,
        revision);
  }

  private Change<Card> withChecklist(Checklist changed, Authorship by) {
    Card checked = new Card(id, board, column, number, position, title,
        description, type, fields, labels, due, changed, assignee, parent,
        attachments,
        revision);
    return Change.of(checked, new CardChecklistChanged(
        by.occurrence(id.value()), changed.done(), changed.total()));
  }
}
