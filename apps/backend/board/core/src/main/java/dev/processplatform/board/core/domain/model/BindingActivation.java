package dev.processplatform.board.core.domain.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.BoardError.FieldRefusal;
import dev.processplatform.board.core.domain.model.BindingFact.BindingActivated;

/**
 * A ativação de um vínculo no quadro como ele está: as colunas, o catálogo de
 * tipos, os outros vínculos e a versão publicada do processo, que o
 * {@code process} descreveu ({@code published} vazio quando ela não existe).
 * Cada recusa vira um campo de {@code binding_invalid}. {@code removed} é a
 * versão inativa da chave, quando o vínculo foi removido: a ativação grava a
 * versão seguinte a ela.
 */
public record BindingActivation(Board board, BoardColumns columns,
    Set<CardTypeId> cardTypes, BoardBindings bindings,
    Optional<PublishedVersion> published,
    Optional<BoardBindingVersion> removed) {

  private static final String INVALID = "O vínculo não pode ser ativado:"
      + " confira os campos recusados.";
  private static final String TRIGGER_FIELD = "triggerColumnId";

  public BindingActivation {
    Objects.requireNonNull(board, "board");
    Objects.requireNonNull(columns, "columns");
    Objects.requireNonNull(bindings, "bindings");
    Objects.requireNonNull(published, "published");
    Objects.requireNonNull(removed, "removed");
    cardTypes = Set.copyOf(cardTypes);
  }

  /** A ativação de uma chave que nunca foi removida. */
  public BindingActivation(Board board, BoardColumns columns,
      Set<CardTypeId> cardTypes, BoardBindings bindings,
      Optional<PublishedVersion> published) {
    this(board, columns, cardTypes, bindings, published, Optional.empty());
  }

  /**
   * A versão seguinte do vínculo, ou a primeira; o mesmo conteúdo da versão
   * em uso não muda nada.
   */
  public Change<BoardBindingVersion> activate(BindingKey key,
      BindingTerms terms, Authorship by) {
    List<FieldRefusal> refusals = new ArrayList<>();
    refuseTrigger(key, terms.trigger(), refusals);
    refuseProcess(terms, refusals);
    refuseGuarded(terms, refusals);
    if (!refusals.isEmpty()) {
      throw BoardError.bindingInvalid(INVALID, refusals);
    }
    Optional<BoardBindingVersion> previous = bindings.find(key);
    if (previous.isPresent() && previous.get().terms().equals(terms)) {
      return Change.none(previous.get());
    }
    int version = lastVersion(previous) + 1;
    BoardBindingVersion activated = new BoardBindingVersion(board.id(), key,
        version, terms, by.actor().value(), by.at());
    ProcessVersionRef process = terms.process();
    return Change.of(activated,
        new BindingActivated(by.occurrence(activated.aggregateId()),
            board.id().value(), key.value(), version, process.processId(),
            process.number()));
  }

  private int lastVersion(Optional<BoardBindingVersion> inUse) {
    if (inUse.isPresent()) {
      return inUse.get().version();
    }
    return removed.map(BoardBindingVersion::version).orElse(0);
  }

  private void refuseTrigger(BindingKey key, BindingTrigger trigger,
      List<FieldRefusal> refusals) {
    ColumnId column = trigger.column();
    if (columns.find(column).isEmpty()) {
      refusals.add(new FieldRefusal(TRIGGER_FIELD,
          "A coluna de início precisa ser do quadro."));
    } else if (board.isDoneColumn(column)) {
      refusals.add(new FieldRefusal(TRIGGER_FIELD,
          "A coluna de início não pode ser a de conclusão do quadro."));
    }
    Optional<CardTypeId> type = trigger.cardType().type();
    if (type.isPresent() && !cardTypes.contains(type.get())) {
      refusals.add(new FieldRefusal("cardTypeId",
          "O tipo de cartão precisa ser do catálogo do quadro."));
    }
    for (BoardBindingVersion other : bindings.current()) {
      if (!other.key().equals(key) && other.trigger().equals(trigger)) {
        refusals.add(new FieldRefusal(TRIGGER_FIELD, "O vínculo "
            + other.key().value() + " já inicia um processo quando um"
            + " cartão desse tipo entra nesta coluna."));
      }
    }
  }

  private void refuseProcess(BindingTerms terms, List<FieldRefusal> refusals) {
    int number = terms.process().number();
    if (published.isEmpty()) {
      refusals.add(new FieldRefusal("processVersion",
          "A versão " + number + " do processo não está publicada."));
    } else if (!published.get().active()) {
      refusals.add(new FieldRefusal("processVersion", "A versão " + number
          + " do processo foi desativada e não aceita novos inícios."));
    }
    List<MilestoneColumn> milestones = terms.milestones();
    for (int index = 0; index < milestones.size(); index++) {
      refuseMilestone(milestones.get(index), "milestones[" + index + "]",
          refusals);
    }
  }

  private void refuseMilestone(MilestoneColumn target, String field,
      List<FieldRefusal> refusals) {
    String milestone = target.milestone();
    boolean unknown = published.isPresent()
        && !published.get().hasMilestone(milestone);
    if (unknown) {
      refusals.add(new FieldRefusal(field + ".milestone", "O marco "
          + milestone + " não existe na versão do processo."));
    }
    if (columns.find(target.column()).isEmpty()) {
      refusals.add(new FieldRefusal(field + ".columnId", "A coluna do marco "
          + milestone + " precisa ser do quadro."));
    }
  }

  private void refuseGuarded(BindingTerms terms, List<FieldRefusal> refusals) {
    List<ColumnId> guarded = terms.guarded();
    for (int index = 0; index < guarded.size(); index++) {
      ColumnId column = guarded.get(index);
      String field = "guardedColumnIds[" + index + "]";
      if (columns.find(column).isEmpty()) {
        refusals.add(new FieldRefusal(field,
            "A coluna protegida precisa ser do quadro."));
      } else if (column.equals(terms.trigger().column())) {
        refusals.add(new FieldRefusal(field, "A coluna de início não é"
            + " protegida: é nela que a pessoa põe o cartão."));
      }
    }
  }
}
