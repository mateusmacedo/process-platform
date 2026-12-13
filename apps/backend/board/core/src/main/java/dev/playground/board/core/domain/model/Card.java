package dev.playground.board.core.domain.model;

import dev.playground.board.core.BoardError;
import dev.playground.board.core.domain.model.CardFact.AttachmentAdded;
import dev.playground.board.core.domain.model.CardFact.AttachmentRemoved;
import dev.playground.board.core.domain.model.CardFact.CardCreated;
import dev.playground.board.core.domain.model.CardFact.CardDescriptionChanged;
import dev.playground.board.core.domain.model.CardFact.CardLabelsChanged;
import dev.playground.board.core.domain.model.CardFact.CardMoved;
import dev.playground.board.core.domain.model.CardFact.CardRetitled;
import dev.playground.board.core.domain.model.CardFact.LabelRef;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Cartão de um quadro, numa coluna e numa posição dela. Cada mudança devolve
 * o cartão novo e o fato dela, e a que não muda nada não tem fato; as regras
 * de cada papel do cartão ficam nas classes {@code Card<Papel>} deste pacote
 * e em {@link RelationChange}.
 */
public record Card(CardId id, BoardId board, ColumnId column, long number,
    Position position, String title, String description,
    Optional<CardTypeId> type, CardFieldValues fields, List<LabelId> labels,
    Optional<CardDue> due, Checklist checklist, Optional<PersonId> assignee,
    Optional<CardId> parent, List<CardId> blockers, List<CardId> relations,
    ChildCounts children, int attachments, Optional<Archival> archival,
    Revision revision, Optional<RunReservation> run,
    Optional<StepDelegation> delegation,
    Optional<CapacityWait> capacityWait) {

  public static final int TITLE_MAX_LENGTH = 200;
  public static final int DESCRIPTION_MAX_LENGTH = 10_000;
  public static final int ATTACHMENTS_MAX = 50;
  static final String THE_CARD = "O cartão ";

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
    Objects.requireNonNull(run, "run");
    Objects.requireNonNull(delegation, "delegation");
    Objects.requireNonNull(capacityWait, "capacityWait");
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
    if (repeats(labels)) {
      throw new IllegalArgumentException(
          "o cartão não repete etiqueta: " + id.value());
    }
    if (attachments < 0) {
      throw new IllegalArgumentException(
          "a contagem de anexos não é negativa: " + id.value());
    }
    if (repeats(blockers) || blockers.contains(id)) {
      throw new IllegalArgumentException(
          "o cartão não repete bloqueador nem bloqueia a si: " + id.value());
    }
    if (repeats(relations) || relations.contains(id)) {
      throw new IllegalArgumentException(
          "o cartão não repete relação nem se relaciona consigo: "
              + id.value());
    }
    if (capacityWait.filter(wait -> !wait.card().equals(id)).isPresent()) {
      throw new IllegalArgumentException(
          "a espera por vaga é de outro cartão: " + id.value());
    }
  }

  /**
   * O cartão que não espera vaga na coluna de um marco: qualquer cartão fora
   * de uma espera ({@link CardCapacityWaits}).
   */
  public Card(CardId id, BoardId board, ColumnId column, long number,
      Position position, String title, String description,
      Optional<CardTypeId> type, CardFieldValues fields, List<LabelId> labels,
      Optional<CardDue> due, Checklist checklist, Optional<PersonId> assignee,
      Optional<CardId> parent, List<CardId> blockers, List<CardId> relations,
      ChildCounts children, int attachments, Optional<Archival> archival,
      Revision revision, Optional<RunReservation> run,
      Optional<StepDelegation> delegation) {
    this(id, board, column, number, position, title, description, type,
        fields, labels, due, checklist, assignee, parent, blockers, relations,
        children, attachments, archival, revision, run, delegation,
        Optional.empty());
  }

  /**
   * O cartão que não executa etapa delegada de outro cartão: qualquer cartão
   * que não nasceu de uma delegação ({@link CardDelegating}).
   */
  public Card(CardId id, BoardId board, ColumnId column, long number,
      Position position, String title, String description,
      Optional<CardTypeId> type, CardFieldValues fields, List<LabelId> labels,
      Optional<CardDue> due, Checklist checklist, Optional<PersonId> assignee,
      Optional<CardId> parent, List<CardId> blockers, List<CardId> relations,
      ChildCounts children, int attachments, Optional<Archival> archival,
      Revision revision, Optional<RunReservation> run) {
    this(id, board, column, number, position, title, description, type,
        fields, labels, due, checklist, assignee, parent, blockers, relations,
        children, attachments, archival, revision, run, Optional.empty());
  }

  /**
   * O cartão sem execução reservada: o novo, a cópia e o que nunca iniciou um
   * processo ({@link CardRunning}).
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
        children, attachments, archival, revision, Optional.empty());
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
    Card retitled = withTitle(newTitle);
    if (retitled.title().equals(title)) {
      return Change.none(this);
    }
    return Change.of(retitled,
        new CardRetitled(by.occurrence(id.value()), retitled.title()));
  }

  /** Troca a descrição; texto em branco deixa o cartão sem ela. */
  public Change<Card> changeDescription(String newDescription, Authorship by) {
    Card described = withDescription(newDescription);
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
    return Change.of(placedAt(targetColumn, targetPosition),
        new CardMoved(by.occurrence(id.value()), column.value(),
            targetColumn.value(), targetPosition.value()));
  }

  /**
   * O cartão noutra posição da mesma coluna, sem fato: ele muda de lugar só
   * para abrir espaço a um cartão que entra ao lado.
   */
  public Card shiftedTo(Position newPosition) {
    return placedAt(column, newPosition);
  }

  /**
   * As etiquetas do cartão que o catálogo do quadro ainda tem, na ordem em
   * que entraram no cartão; a que o catálogo perdeu fica no cartão até a
   * próxima mudança das etiquetas dele.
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
   * O cartão como pai de mais um filho, que entrou na coluna; a contagem dos
   * filhos diretos por coluna muda sem fato no pai.
   */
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
   * O cartão novo com o responsável e as etiquetas do pai, as que o catálogo
   * do quadro ainda tem; o que o pai não tem, o filho também não ganha.
   */
  public Card inheritFrom(Card from, BoardLabels catalog) {
    return withLabels(from.labelsIn(catalog))
        .withAssignee(from.assignee().or(() -> assignee));
  }

  public boolean isArchived() {
    return archival.isPresent();
  }

  /**
   * Recusa com {@code conflict} a mudança do cartão arquivado, que fica como
   * saiu até ser restaurado ({@link CardArchiving}).
   */
  public void requireLive() {
    if (isArchived()) {
      throw BoardError.conflict(THE_CARD + title
          + " está arquivado: restaure-o antes de mudá-lo.");
    }
  }

  public boolean isIn(ColumnId candidate) {
    return column.equals(candidate);
  }

  /**
   * O código do cartão, como {@code QD-12}: o número vem do quadro na criação
   * e nunca é reaproveitado.
   */
  public String code(CodePrefix prefix) {
    return prefix.value() + "-" + number;
  }

  /**
   * Conta o anexo que entra no cartão, que fica fora dele e muda a revisão
   * dele; o cartão que já tem {@value #ATTACHMENTS_MAX} anexos recusa com
   * {@code conflict}.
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

  Card placedAt(ColumnId newColumn, Position newPosition) {
    return new Card(id, board, newColumn, number, newPosition, title,
        description, type, fields, labels, due, checklist, assignee, parent,
        blockers, relations, children, attachments, archival, revision, run,
        delegation, capacityWait);
  }

  Card withType(Optional<CardTypeId> newType, CardFieldValues values) {
    return new Card(id, board, column, number, position, title, description,
        newType, values, labels, due, checklist, assignee, parent, blockers,
        relations, children, attachments, archival, revision, run, delegation,
        capacityWait);
  }

  Card withLabels(List<LabelId> changed) {
    return new Card(id, board, column, number, position, title, description,
        type, fields, changed, due, checklist, assignee, parent, blockers,
        relations, children, attachments, archival, revision, run, delegation,
        capacityWait);
  }

  Card withDue(Optional<CardDue> changed) {
    return new Card(id, board, column, number, position, title, description,
        type, fields, labels, changed, checklist, assignee, parent, blockers,
        relations, children, attachments, archival, revision, run, delegation,
        capacityWait);
  }

  Card withChecklist(Checklist changed) {
    return new Card(id, board, column, number, position, title, description,
        type, fields, labels, due, changed, assignee, parent, blockers,
        relations, children, attachments, archival, revision, run, delegation,
        capacityWait);
  }

  Card withAssignee(Optional<PersonId> changed) {
    return new Card(id, board, column, number, position, title, description,
        type, fields, labels, due, checklist, changed, parent, blockers,
        relations, children, attachments, archival, revision, run, delegation,
        capacityWait);
  }

  Card withParent(Optional<CardId> changed) {
    return new Card(id, board, column, number, position, title, description,
        type, fields, labels, due, checklist, assignee, changed, blockers,
        relations, children, attachments, archival, revision, run, delegation,
        capacityWait);
  }

  Card withBlockers(List<CardId> changed) {
    return new Card(id, board, column, number, position, title, description,
        type, fields, labels, due, checklist, assignee, parent, changed,
        relations, children, attachments, archival, revision, run, delegation,
        capacityWait);
  }

  Card withRelations(List<CardId> changed) {
    return new Card(id, board, column, number, position, title, description,
        type, fields, labels, due, checklist, assignee, parent, blockers,
        changed, children, attachments, archival, revision, run, delegation,
        capacityWait);
  }

  Card withArchival(Optional<Archival> changed) {
    return new Card(id, board, column, number, position, title, description,
        type, fields, labels, due, checklist, assignee, parent, blockers,
        relations, children, attachments, changed, revision, run, delegation,
        capacityWait);
  }

  Card withRun(Optional<RunReservation> changed) {
    return new Card(id, board, column, number, position, title, description,
        type, fields, labels, due, checklist, assignee, parent, blockers,
        relations, children, attachments, archival, revision, changed,
        delegation, capacityWait);
  }

  Card withDelegation(Optional<StepDelegation> changed) {
    return new Card(id, board, column, number, position, title, description,
        type, fields, labels, due, checklist, assignee, parent, blockers,
        relations, children, attachments, archival, revision, run,
        changed, capacityWait);
  }

  Card withCapacityWait(Optional<CapacityWait> changed) {
    return new Card(id, board, column, number, position, title, description,
        type, fields, labels, due, checklist, assignee, parent, blockers,
        relations, children, attachments, archival, revision, run, delegation,
        changed);
  }

  private Card withTitle(String changed) {
    return new Card(id, board, column, number, position, changed,
        description, type, fields, labels, due, checklist, assignee, parent,
        blockers, relations, children, attachments, archival, revision, run,
        delegation, capacityWait);
  }

  private Card withDescription(String changed) {
    return new Card(id, board, column, number, position, title, changed,
        type, fields, labels, due, checklist, assignee, parent, blockers,
        relations, children, attachments, archival, revision, run, delegation,
        capacityWait);
  }

  private Card withChildren(ChildCounts changed) {
    return new Card(id, board, column, number, position, title, description,
        type, fields, labels, due, checklist, assignee, parent, blockers,
        relations, changed, attachments, archival, revision, run, delegation,
        capacityWait);
  }

  private Card withAttachments(int count) {
    return new Card(id, board, column, number, position, title, description,
        type, fields, labels, due, checklist, assignee, parent, blockers,
        relations, children, count, archival, revision, run, delegation,
        capacityWait);
  }

  private void requireOwn(Attachment attachment) {
    if (!attachment.card().equals(id)) {
      throw new IllegalArgumentException(
          "o anexo é de outro cartão: " + attachment.id().value());
    }
  }

  private static boolean repeats(List<?> ids) {
    return new HashSet<>(ids).size() != ids.size();
  }
}
