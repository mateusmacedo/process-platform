package dev.playground.board.core.domain.model;

import dev.playground.board.core.BoardError;
import dev.playground.board.core.domain.model.CardFact.AttachmentAdded;
import dev.playground.board.core.domain.model.CardFact.AttachmentRemoved;
import dev.playground.board.core.domain.model.CardFact.BlockerAdded;
import dev.playground.board.core.domain.model.CardFact.BlockerRemoved;
import dev.playground.board.core.domain.model.CardFact.CardArchived;
import dev.playground.board.core.domain.model.CardFact.CardAssigned;
import dev.playground.board.core.domain.model.CardFact.CardChecklistChanged;
import dev.playground.board.core.domain.model.CardFact.CardCopied;
import dev.playground.board.core.domain.model.CardFact.CardCreated;
import dev.playground.board.core.domain.model.CardFact.CardDescriptionChanged;
import dev.playground.board.core.domain.model.CardFact.CardDueChanged;
import dev.playground.board.core.domain.model.CardFact.CardDueCleared;
import dev.playground.board.core.domain.model.CardFact.CardDueCompleted;
import dev.playground.board.core.domain.model.CardFact.CardDueReopened;
import dev.playground.board.core.domain.model.CardFact.CardFieldsChanged;
import dev.playground.board.core.domain.model.CardFact.CardLabelsChanged;
import dev.playground.board.core.domain.model.CardFact.CardMoved;
import dev.playground.board.core.domain.model.CardFact.CardParentChanged;
import dev.playground.board.core.domain.model.CardFact.CardRef;
import dev.playground.board.core.domain.model.CardFact.CardRestored;
import dev.playground.board.core.domain.model.CardFact.CardRetitled;
import dev.playground.board.core.domain.model.CardFact.CardTypeChanged;
import dev.playground.board.core.domain.model.CardFact.CardTypeCleared;
import dev.playground.board.core.domain.model.CardFact.CardUnassigned;
import dev.playground.board.core.domain.model.CardFact.ChecklistItemConverted;
import dev.playground.board.core.domain.model.CardFact.LabelRef;
import dev.playground.board.core.domain.model.CardFact.RelationAdded;
import dev.playground.board.core.domain.model.CardFact.RelationRef;
import dev.playground.board.core.domain.model.CardFact.RelationRemoved;
import dev.playground.board.core.domain.model.LegacyFact.CardLegacyCleared;
import dev.playground.board.core.domain.model.LegacyFact.CardLegacyStored;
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
 * sair um anexo muda o cartão, e por isso a revisão dele. {@code assignee} é
 * o responsável, pelo ID interno da pessoa, que participava do workspace
 * quando foi escolhida; quem sai do workspace continua aqui até alguém tirar
 * ou trocar o responsável, porque o cartão não sabe da saída. {@code parent} é o
 * pai, do mesmo quadro; {@code blockers} são os cartões do mesmo quadro que o
 * bloqueiam, na ordem em que entraram; {@code relations} são os cartões de
 * outros quadros do workspace relacionados a ele, na ordem em que entraram, e
 * cada um deles também lista este; e {@code children} conta os filhos
 * diretos por coluna, que mudam com os filhos e não geram fato no pai.
 * {@code archival} é o arquivamento: o cartão arquivado guarda a coluna e a
 * posição de onde saiu, fica fora da ocupação dela e da contagem de filhos do
 * pai, e não muda até ser restaurado. {@code legacy} são os campos de
 * transição do motor de processos do painel, que o cartão guarda sem ler e a
 * cópia não leva. Cada mudança devolve o cartão novo e o fato dela; a que não
 * muda nada não tem fato.
 */
public record Card(CardId id, BoardId board, ColumnId column, long number,
    Position position, String title, String description,
    Optional<CardTypeId> type, CardFieldValues fields, List<LabelId> labels,
    Optional<CardDue> due, Checklist checklist, Optional<PersonId> assignee,
    Optional<CardId> parent, List<CardId> blockers, List<CardId> relations,
    ChildCounts children, int attachments, Optional<Archival> archival,
    Revision revision, LegacyFields legacy) {

  public static final int TITLE_MAX_LENGTH = 200;
  public static final int DESCRIPTION_MAX_LENGTH = 10_000;
  public static final int ATTACHMENTS_MAX = 50;
  public static final int BLOCKERS_MAX = 20;
  public static final int RELATIONS_MAX = 50;
  public static final String COPY_MARK = " (cópia)";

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
    Objects.requireNonNull(children, "children");
    Objects.requireNonNull(archival, "archival");
    Objects.requireNonNull(revision, "revision");
    Objects.requireNonNull(legacy, "legacy");
    labels = List.copyOf(labels);
    blockers = List.copyOf(blockers);
    relations = List.copyOf(relations);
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
    if (new HashSet<>(blockers).size() != blockers.size()
        || blockers.contains(id)) {
      throw new IllegalArgumentException(
          "o cartão não repete bloqueador nem bloqueia a si: " + id.value());
    }
    if (new HashSet<>(relations).size() != relations.size()
        || relations.contains(id)) {
      throw new IllegalArgumentException(
          "o cartão não repete relação nem se relaciona consigo: "
              + id.value());
    }
  }

  /**
   * O cartão sem campos de transição: o novo, a cópia e o que o motor do
   * painel ainda não usou.
   */
  public Card(CardId id, BoardId board, ColumnId column, long number,
      Position position, String title, String description,
      Optional<CardTypeId> type, CardFieldValues fields, List<LabelId> labels,
      Optional<CardDue> due, Checklist checklist, Optional<PersonId> assignee,
      Optional<CardId> parent, List<CardId> blockers, List<CardId> relations,
      ChildCounts children, int attachments, Optional<Archival> archival,
      Revision revision) {
    this(id, board, column, number, position, title, description, type,
        fields, labels, due, checklist, assignee, parent, blockers, relations,
        children, attachments, archival, revision, LegacyFields.none());
  }

  /** O cartão que está nas colunas, sem arquivamento e sem relações. */
  public Card(CardId id, BoardId board, ColumnId column, long number,
      Position position, String title, String description,
      Optional<CardTypeId> type, CardFieldValues fields, List<LabelId> labels,
      Optional<CardDue> due, Checklist checklist, Optional<PersonId> assignee,
      Optional<CardId> parent, List<CardId> blockers, ChildCounts children,
      int attachments, Revision revision) {
    this(id, board, column, number, position, title, description, type,
        fields, labels, due, checklist, assignee, parent, blockers, List.of(),
        children, attachments, Optional.empty(), revision);
  }

  /** O cartão sem bloqueadores e sem filhos. */
  public Card(CardId id, BoardId board, ColumnId column, long number,
      Position position, String title, String description,
      Optional<CardTypeId> type, CardFieldValues fields, List<LabelId> labels,
      Optional<CardDue> due, Checklist checklist, Optional<PersonId> assignee,
      Optional<CardId> parent, int attachments, Revision revision) {
    this(id, board, column, number, position, title, description, type,
        fields, labels, due, checklist, assignee, parent, List.of(),
        ChildCounts.none(), attachments, revision);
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
        blockers, relations, children,
        attachments, archival,
        revision, legacy);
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
        blockers, relations, children,
        attachments, archival,
        revision, legacy);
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
        parent, blockers, relations, children, attachments, archival, revision,
        legacy);
    return Change.of(moved, new CardMoved(by.occurrence(id.value()),
        column.value(), targetColumn.value(), targetPosition.value()));
  }

  /**
   * O cartão noutra posição da mesma coluna, sem fato: ele muda de lugar só
   * para abrir espaço a um cartão que entra ao lado.
   */
  public Card shiftedTo(Position newPosition) {
    return new Card(id, board, column, number, newPosition, title, description,
        type, fields, labels, due, checklist, assignee, parent, blockers,
        relations,
        children, attachments, archival,
        revision, legacy);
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
        assignee, parent, blockers, relations, children, attachments, archival,
        revision, legacy);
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
        checklist, assignee, parent, blockers, relations, children, attachments,
        archival,
        revision, legacy);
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
        blockers, relations, children,
        attachments, archival,
        revision, legacy);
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

  /**
   * Põe como responsável o membro do workspace que o {@code access} confirmou
   * na hora do comando; o mesmo responsável não muda nada.
   */
  public Change<Card> assignTo(WorkspaceMember member, Authorship by) {
    if (!member.workspace().equals(by.workspace())) {
      throw new IllegalArgumentException(
          "o responsável participa de outro workspace: "
              + member.person().value());
    }
    if (assignee.equals(Optional.of(member.person()))) {
      return Change.none(this);
    }
    return Change.of(withAssignee(Optional.of(member.person())),
        new CardAssigned(by.occurrence(id.value()), member.person().value(),
            member.name()));
  }

  /**
   * Tira o responsável, também o que já saiu do workspace; sem ele, nada
   * muda.
   */
  /**
   * Guarda o valor de um campo de transição do cartão, sem ler; o mesmo valor
   * fica como está, sem fato.
   */
  public Change<Card> storeLegacy(LegacyValue value, Authorship by) {
    requireCardField(value.field());
    Optional<String> current = legacy.value(value.field());
    if (current.isPresent() && current.get().equals(value.json())) {
      return Change.none(this);
    }
    return Change.of(withLegacy(legacy.with(value)), new CardLegacyStored(
        by.occurrence(id.value()), value.field().jsonName()));
  }

  /** Tira o campo de transição do cartão; sem ele, fica como está. */
  public Change<Card> clearLegacy(LegacyField field, Authorship by) {
    requireCardField(field);
    if (legacy.value(field).isEmpty()) {
      return Change.none(this);
    }
    return Change.of(withLegacy(legacy.without(field)),
        new CardLegacyCleared(by.occurrence(id.value()), field.jsonName()));
  }

  public Change<Card> unassign(Authorship by) {
    if (assignee.isEmpty()) {
      return Change.none(this);
    }
    return Change.of(withAssignee(Optional.empty()),
        new CardUnassigned(by.occurrence(id.value()), assignee.get().value()));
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

  /**
   * O item sai do checklist e vira o cartão filho {@code child}; o filho nasce
   * à parte, com o texto do item como título.
   */
  public Change<Card> convertChecklistItem(ChecklistItemId itemId,
      CardId child, Authorship by) {
    ChecklistItem item = checklist.require(itemId);
    Card converted = new Card(id, board, column, number, position, title,
        description, type, fields, labels, due, checklist.without(itemId),
        assignee, parent, blockers, relations, children, attachments, archival,
        revision, legacy);
    return Change.of(converted,
        new ChecklistItemConverted(by.occurrence(id.value()),
            itemId.value(), item.text(),
            new CardRef(child.value(), item.text())));
  }

  /**
   * Põe o cartão sob o pai, do mesmo quadro; {@code current} é o pai de agora,
   * quando há. O mesmo pai não muda nada. Quem chama confere antes que o pai
   * não descende do cartão ({@link #refuseParentCycle(Card)}).
   */
  public Change<Card> nestUnder(Card newParent, Optional<Card> current,
      Authorship by) {
    if (newParent.id().equals(id)) {
      throw BoardError.invalidInput("Um cartão não pode ser pai de si mesmo");
    }
    if (!newParent.board().equals(board)) {
      throw BoardError
          .invalidInput("O pai precisa ser um cartão do mesmo quadro");
    }
    if (newParent.isArchived()) {
      throw BoardError.conflict("O cartão " + newParent.title()
          + " está arquivado e não pode ser pai de outro cartão.");
    }
    if (parent.isPresent() && parent.get().equals(newParent.id())) {
      return Change.none(this);
    }
    return Change.of(withParent(Optional.of(newParent.id())),
        new CardParentChanged(by.occurrence(id.value()),
            currentRef(current), CardRef.of(newParent)));
  }

  /** Solta o cartão do pai; {@code current} é o pai, quando ainda existe. */
  public Change<Card> unnest(Optional<Card> current, Authorship by) {
    if (parent.isEmpty()) {
      return Change.none(this);
    }
    return Change.of(withParent(Optional.empty()),
        new CardParentChanged(by.occurrence(id.value()), currentRef(current),
            null));
  }

  /** A recusa do pai que descende do cartão e fecharia um ciclo. */
  public BoardError refuseParentCycle(Card descendant) {
    return BoardError.conflict("O cartão " + descendant.title()
        + " descende de " + title + ": o pai fecharia um ciclo.");
  }

  /** O cartão como pai de mais um filho, que entrou na coluna. */
  public Card childEntered(ColumnId childColumn) {
    return withChildren(children.entered(childColumn));
  }

  /** O cartão como pai de um filho a menos na coluna. */
  public Card childLeft(ColumnId childColumn) {
    return withChildren(children.left(childColumn));
  }

  /** O cartão como pai de um filho que mudou de coluna. */
  public Card childMoved(ColumnId from, ColumnId to) {
    return withChildren(children.moved(from, to));
  }

  /**
   * Faz {@code blocker}, do mesmo quadro, bloquear o cartão; o que já bloqueia
   * não muda nada. Quem chama confere antes que o bloqueador não depende do
   * cartão ({@link #refuseBlockerCycle(Card)}).
   */
  public Change<Card> addBlocker(Card blocker, Authorship by) {
    if (blocker.id().equals(id)) {
      throw BoardError
          .invalidInput("Um cartão não pode bloquear a si mesmo");
    }
    if (!blocker.board().equals(board)) {
      throw BoardError
          .invalidInput("O bloqueador precisa ser um cartão do mesmo quadro");
    }
    if (blocker.isArchived()) {
      throw BoardError.conflict("O cartão " + blocker.title()
          + " está arquivado e não pode bloquear outro cartão.");
    }
    if (blockers.contains(blocker.id())) {
      return Change.none(this);
    }
    if (blockers.size() >= BLOCKERS_MAX) {
      throw BoardError.conflict(
          "O cartão tem no máximo " + BLOCKERS_MAX + " bloqueadores.");
    }
    List<CardId> grown = new ArrayList<>(blockers);
    grown.add(blocker.id());
    return Change.of(withBlockers(grown),
        new BlockerAdded(by.occurrence(id.value()), CardRef.of(blocker)));
  }

  /**
   * Tira o bloqueador do cartão; {@code blocker} é o cartão dele, quando
   * ainda existe. O que não bloqueia não muda nada.
   */
  public Change<Card> removeBlocker(CardId blockerId, Optional<Card> blocker,
      Authorship by) {
    if (!blockers.contains(blockerId)) {
      return Change.none(this);
    }
    List<CardId> kept = new ArrayList<>(blockers);
    kept.remove(blockerId);
    CardRef removed = blocker.map(CardRef::of)
        .orElse(new CardRef(blockerId.value(), null));
    return Change.of(withBlockers(kept),
        new BlockerRemoved(by.occurrence(id.value()), removed));
  }

  /** A recusa do bloqueador que já depende do cartão e fecharia um ciclo. */
  public BoardError refuseBlockerCycle(Card blocker) {
    return BoardError.conflict("O cartão " + blocker.title() + " já depende de "
        + title + ": a dependência fecharia um ciclo.");
  }

  /**
   * Relaciona o cartão com {@code other}, de outro quadro do workspace, que
   * está em {@code otherBoard}; o que já está relacionado não muda nada. Os
   * dois precisam estar nas colunas, e cada um tem até
   * {@value #RELATIONS_MAX} relações.
   */
  public Change<Card> relateTo(Card other, Board otherBoard, Authorship by) {
    requireLive();
    if (other.id().equals(id)) {
      throw BoardError
          .invalidInput("Um cartão não pode se relacionar consigo mesmo");
    }
    if (other.board().equals(board)) {
      throw BoardError
          .invalidInput("O cartão relacionado precisa ser de outro quadro");
    }
    if (other.isArchived()) {
      throw BoardError.conflict("O cartão " + other.title()
          + " está arquivado e não pode ser relacionado.");
    }
    if (relations.contains(other.id())) {
      return Change.none(this);
    }
    if (relations.size() >= RELATIONS_MAX) {
      throw BoardError.conflict("O cartão " + title + " tem no máximo "
          + RELATIONS_MAX + " relações.");
    }
    List<CardId> grown = new ArrayList<>(relations);
    grown.add(other.id());
    return Change.of(withRelations(grown), new RelationAdded(
        by.occurrence(id.value()), RelationRef.of(other, otherBoard)));
  }

  /**
   * Desfaz a relação com {@code other}, que está em {@code otherBoard}; a que
   * não existe não muda nada. Vale também quando a outra ponta está
   * arquivada, que perde a relação junto.
   */
  public Change<Card> unrelateFrom(Card other, Board otherBoard,
      Authorship by) {
    if (!relations.contains(other.id())) {
      return Change.none(this);
    }
    List<CardId> kept = new ArrayList<>(relations);
    kept.remove(other.id());
    return Change.of(withRelations(kept), new RelationRemoved(
        by.occurrence(id.value()), RelationRef.of(other, otherBoard)));
  }

  /**
   * O cartão novo com o responsável e as etiquetas do pai, as que o catálogo
   * do quadro ainda tem; o que o pai não tem, o filho também não ganha.
   */
  public Card inheritFrom(Card from, BoardLabels catalog) {
    return new Card(id, board, column, number, position, title, description,
        type, fields, from.labelsIn(catalog), due, checklist,
        from.assignee().or(() -> assignee), parent, blockers, relations,
        children,
        attachments, archival, revision, legacy);
  }

  public boolean isArchived() {
    return archival.isPresent();
  }

  /**
   * Recusa com {@code conflict} a mudança do cartão arquivado, que fica como
   * saiu até ser restaurado.
   */
  public void requireLive() {
    if (isArchived()) {
      throw BoardError.conflict("O cartão " + title
          + " está arquivado: restaure-o antes de mudá-lo.");
    }
  }

  /**
   * Tira o cartão das colunas junto com {@code root}, o cartão arquivado, que
   * pode ser ele mesmo; ele guarda a coluna e a posição de onde saiu.
   */
  public Change<Card> archiveWith(Card root, Authorship by) {
    requireLive();
    Card archived = withArchival(
        Optional.of(new Archival(by.at(), root.id())));
    return Change.of(archived, new CardArchived(by.occurrence(id.value()),
        column.value(), refUnlessSelf(root)));
  }

  /**
   * Recusa com {@code conflict} a restauração do cartão que não está
   * arquivado ou que saiu junto com outro, o único que o traz de volta.
   */
  public void requireRestorable() {
    if (archival.isEmpty()) {
      throw BoardError.conflict("O cartão " + title + " não está arquivado.");
    }
    if (!archival.get().isRoot(id)) {
      throw BoardError.conflict("O cartão " + title
          + " foi arquivado junto com outro cartão: restaure aquele cartão"
          + " para trazer este de volta.");
    }
  }

  /**
   * Devolve o cartão arquivado à coluna e à posição de destino, junto com
   * {@code root}, o cartão restaurado, que pode ser ele mesmo. As etiquetas
   * que o catálogo do quadro perdeu enquanto ele estava no arquivo saem dele.
   */
  public Change<Card> restoreWith(Card root, ColumnId targetColumn,
      Position targetPosition, BoardLabels catalog, Authorship by) {
    if (!isArchived()) {
      throw new IllegalStateException(
          "o cartão não está arquivado: " + id.value());
    }
    Card restored = new Card(id, board, targetColumn, number, targetPosition,
        title, description, type, fields, labelsIn(catalog), due, checklist,
        assignee, parent, blockers, relations, children, attachments,
        Optional.empty(),
        revision, legacy);
    return Change.of(restored, new CardRestored(by.occurrence(id.value()),
        targetColumn.value(), refUnlessSelf(root)));
  }

  /**
   * A cópia, cartão novo na mesma coluna, com título, descrição, tipo,
   * valores, etiquetas do catálogo, prazo, checklist e responsável; o resto
   * (bloqueadores, relações, filhos, anexos) fica no original. {@code root}
   * marca a cópia do escolhido, a única com {@value #COPY_MARK} no título.
   */
  public Change<Card> copyAs(CardId copyId, long copyNumber,
      Position copyPosition, Optional<CardId> copyParent, boolean root,
      BoardLabels catalog, CodePrefix prefix, Authorship by) {
    String copyTitle = root ? markedAsCopy() : title;
    Card copy = new Card(copyId, board, column, copyNumber, copyPosition,
        copyTitle, description, type, fields, labelsIn(catalog), due,
        checklist, assignee, copyParent, List.of(), List.of(),
        ChildCounts.none(), 0,
        Optional.empty(), Revision.unsaved(), LegacyFields.none());
    Occurrence occurrence = by.occurrence(copyId.value());
    return new Change<>(copy,
        List.of(
            new CardCreated(occurrence, board.value(), column.value(),
                copyNumber, copyTitle),
            new CardCopied(occurrence, CardRef.of(this), code(prefix))));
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

  private Card withArchival(Optional<Archival> changed) {
    return new Card(id, board, column, number, position, title, description,
        type, fields, labels, due, checklist, assignee, parent, blockers,
        relations,
        children, attachments, changed, revision, legacy);
  }

  /** O cartão arquivado ou restaurado junto, no fato; nulo quando é este. */
  private CardRef refUnlessSelf(Card root) {
    return root.id().equals(id) ? null : CardRef.of(root);
  }

  /**
   * WHY: o título da cópia cabe no teto do título; o original longo perde o
   * fim para caber a marca.
   */
  private String markedAsCopy() {
    int room = TITLE_MAX_LENGTH - COPY_MARK.length();
    String kept = title.length() > room
        ? title.substring(0, room).strip()
        : title;
    return kept + COPY_MARK;
  }

  private Card withParent(Optional<CardId> changed) {
    return new Card(id, board, column, number, position, title, description,
        type, fields, labels, due, checklist, assignee, changed, blockers,
        relations,
        children, attachments, archival, revision, legacy);
  }

  private Card withBlockers(List<CardId> changed) {
    return new Card(id, board, column, number, position, title, description,
        type, fields, labels, due, checklist, assignee, parent, changed,
        relations,
        children, attachments, archival, revision, legacy);
  }

  private Card withRelations(List<CardId> changed) {
    return new Card(id, board, column, number, position, title, description,
        type, fields, labels, due, checklist, assignee, parent, blockers,
        changed, children, attachments, archival, revision, legacy);
  }

  private Card withChildren(ChildCounts changed) {
    return new Card(id, board, column, number, position, title, description,
        type, fields, labels, due, checklist, assignee, parent, blockers,
        relations,
        changed, attachments, archival, revision, legacy);
  }

  /** O pai de agora no fato; sem o cartão dele, só o id, quando há. */
  private CardRef currentRef(Optional<Card> current) {
    if (current.isPresent()) {
      return CardRef.of(current.get());
    }
    return parent.map(id -> new CardRef(id.value(), null)).orElse(null);
  }

  private Card withAttachments(int count) {
    return new Card(id, board, column, number, position, title, description,
        type, fields, labels, due, checklist, assignee, parent, blockers,
        relations,
        children, count, archival,
        revision, legacy);
  }

  private Card withLabels(List<LabelId> changed) {
    return new Card(id, board, column, number, position, title, description,
        type, fields, changed, due, checklist, assignee, parent, blockers,
        relations,
        children, attachments, archival,
        revision, legacy);
  }

  private Card withDue(Optional<CardDue> changed) {
    return new Card(id, board, column, number, position, title, description,
        type, fields, labels, changed, checklist, assignee, parent, blockers,
        relations,
        children, attachments, archival,
        revision, legacy);
  }

  private Card withLegacy(LegacyFields changed) {
    return new Card(id, board, column, number, position, title, description,
        type, fields, labels, due, checklist, assignee, parent, blockers,
        relations, children, attachments, archival, revision, changed);
  }

  private static void requireCardField(LegacyField field) {
    if (field.owner() != LegacyField.Owner.CARD) {
      throw new IllegalArgumentException(
          "o campo de transição não é do cartão: " + field.jsonName());
    }
  }

  private Card withAssignee(Optional<PersonId> changed) {
    return new Card(id, board, column, number, position, title, description,
        type, fields, labels, due, checklist, changed, parent, blockers,
        relations, children, attachments, archival, revision, legacy);
  }

  private Change<Card> withChecklist(Checklist changed, Authorship by) {
    Card checked = new Card(id, board, column, number, position, title,
        description, type, fields, labels, due, changed, assignee, parent,
        blockers, relations, children,
        attachments, archival,
        revision, legacy);
    return Change.of(checked, new CardChecklistChanged(
        by.occurrence(id.value()), changed.done(), changed.total()));
  }
}
