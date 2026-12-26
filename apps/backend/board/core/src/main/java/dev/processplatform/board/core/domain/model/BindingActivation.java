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
 * versão seguinte a ela. {@code claimed} é o que os vínculos por evento do
 * workspace, este inclusive, já seguram do que esta ativação pede.
 */
public record BindingActivation(Board board, BoardColumns columns,
    Set<CardTypeId> cardTypes, BoardBindings bindings,
    Optional<PublishedVersion> published,
    Optional<BoardBindingVersion> removed,
    List<EventStartClaim.Held> claimed) {

  private static final String INVALID = "O vínculo não pode ser ativado:"
      + " confira os campos recusados.";
  private static final String TRIGGER_FIELD = "triggerColumnId";
  private static final String VERSION_FIELD = "processVersion";
  private static final String START_FIELD = "startNodeId";
  private static final String VERSION = "A versão ";

  public BindingActivation {
    Objects.requireNonNull(board, "board");
    Objects.requireNonNull(columns, "columns");
    Objects.requireNonNull(bindings, "bindings");
    Objects.requireNonNull(published, "published");
    Objects.requireNonNull(removed, "removed");
    cardTypes = Set.copyOf(cardTypes);
    claimed = List.copyOf(claimed);
  }

  /** A ativação de uma chave que nunca foi removida, sem reserva alheia. */
  public BindingActivation(Board board, BoardColumns columns,
      Set<CardTypeId> cardTypes, BoardBindings bindings,
      Optional<PublishedVersion> published) {
    this(board, columns, cardTypes, bindings, published, Optional.empty(),
        List.of());
  }

  /**
   * O que a ativação dos termos precisa segurar no workspace; vazio no
   * vínculo por coluna.
   */
  public static List<EventStartClaim> claimsOf(BoardId board, BindingKey key,
      BindingTerms terms, Optional<PublishedVersion> published) {
    if (terms.trigger() instanceof BindingTrigger.ByEvent) {
      return EventStartClaim.of(board, key, terms.process().processId(),
          eventStartsOf(terms, published));
    }
    return List.of();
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
    refuseStarts(terms, refusals);
    refuseClaimed(key, terms, refusals);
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
        version, terms, by.actor().value(), by.at(), true,
        eventStartsOf(terms, published));
    ProcessVersionRef process = terms.process();
    return Change.of(activated,
        new BindingActivated(by.occurrence(activated.aggregateId()),
            board.id().value(), key.value(), version, process.processId(),
            process.number(), terms.trigger().value()));
  }

  private static List<ProcessStart> eventStartsOf(BindingTerms terms,
      Optional<PublishedVersion> published) {
    if (terms.trigger() instanceof BindingTrigger.ByEvent) {
      return published.map(PublishedVersion::eventStarts).orElse(List.of());
    }
    return List.of();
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
      if (!other.key().equals(key) && firesWith(other.trigger(), trigger)) {
        refusals.add(new FieldRefusal(TRIGGER_FIELD, "O vínculo "
            + other.key().value() + " já inicia um processo quando um"
            + " cartão desse tipo entra nesta coluna."));
      }
    }
  }

  /**
   * WHY: a comparação ignora o Início escolhido, porque dois vínculos com a
   * mesma coluna e o mesmo tipo disparam juntos, seja qual for o Início.
   */
  private static boolean firesWith(BindingTrigger other,
      BindingTrigger trigger) {
    return other instanceof BindingTrigger.ByColumn current
        && trigger instanceof BindingTrigger.ByColumn asked
        && current.firesWith(asked);
  }

  /**
   * O Início por onde o vínculo começa precisa existir na versão. WHY: a
   * versão descrita sem nenhum Início não recusa o vínculo por coluna, que o
   * {@code run} confere de novo no pedido.
   */
  private void refuseStarts(BindingTerms terms, List<FieldRefusal> refusals) {
    if (published.isEmpty()) {
      return;
    }
    if (terms.trigger() instanceof BindingTrigger.ByColumn byColumn) {
      refusePlainStart(byColumn, published.get(), refusals);
    } else {
      refuseEventStarts(published.get(), refusals);
    }
  }

  private static void refusePlainStart(BindingTrigger.ByColumn trigger,
      PublishedVersion version, List<FieldRefusal> refusals) {
    if (trigger.start().isPresent()) {
      refuseChosen(trigger.start().get(), version, refusals);
      return;
    }
    int plain = version.plainStarts().size();
    if (plain > 1) {
      refusals.add(new FieldRefusal(START_FIELD, VERSION
          + version.ref().number() + " do processo tem " + plain
          + " inícios sem gatilho: escolha por qual deles o vínculo começa."));
    } else if (plain == 0 && !version.starts().isEmpty()) {
      refusals.add(new FieldRefusal(VERSION_FIELD, VERSION
          + version.ref().number() + " do processo só começa por evento: use"
          + " um vínculo por evento."));
    }
  }

  private static void refuseChosen(String nodeId, PublishedVersion version,
      List<FieldRefusal> refusals) {
    Optional<ProcessStart> chosen = version.start(nodeId);
    if (chosen.isEmpty()) {
      refusals.add(new FieldRefusal(START_FIELD,
          "O início escolhido não existe na versão "
              + version.ref().number() + " do processo."));
    } else if (!chosen.get().isPlain()) {
      refusals.add(new FieldRefusal(START_FIELD,
          "O início escolhido começa por evento: escolha um sem gatilho."));
    }
  }

  private static void refuseEventStarts(PublishedVersion version,
      List<FieldRefusal> refusals) {
    if (version.eventStarts().isEmpty()) {
      refusals.add(new FieldRefusal(VERSION_FIELD, VERSION
          + version.ref().number() + " do processo não tem início por evento:"
          + " publique uma versão nova com ele."));
    }
  }

  private void refuseClaimed(BindingKey key, BindingTerms terms,
      List<FieldRefusal> refusals) {
    List<EventStartClaim> wanted = claimsOf(board.id(), key, terms,
        published);
    for (EventStartClaim.Held held : claimed) {
      if (held.blocks(wanted)) {
        refusals.add(refusalOf(held));
      }
    }
  }

  private static FieldRefusal refusalOf(EventStartClaim.Held held) {
    EventStartClaim claim = held.claim();
    String owner = "o vínculo " + claim.key().value() + " do quadro "
        + held.boardName();
    return switch (claim.subject()) {
      case PROCESS -> new FieldRefusal("processId",
          "O processo já inicia por evento: " + owner + " está ativo.");
      case MESSAGE -> new FieldRefusal(VERSION_FIELD, "A mensagem "
          + claim.name() + " já inicia outro processo: " + owner
          + " a recebe.");
    };
  }

  private void refuseProcess(BindingTerms terms, List<FieldRefusal> refusals) {
    int number = terms.process().number();
    if (published.isEmpty()) {
      refusals.add(new FieldRefusal(VERSION_FIELD,
          VERSION + number + " do processo não está publicada."));
    } else if (!published.get().active()) {
      refusals.add(new FieldRefusal(VERSION_FIELD, VERSION + number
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
