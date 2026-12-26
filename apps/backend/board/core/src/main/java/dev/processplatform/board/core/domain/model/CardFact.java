package dev.processplatform.board.core.domain.model;

import java.util.List;
import java.util.Objects;

/**
 * Fatos do cartão (ADR 0037), dos quais sai o histórico dele.
 *
 * <p>
 * NOTE: a mudança de descrição não leva o texto, como o histórico do painel,
 * que só registra que ela mudou.
 */
public sealed interface CardFact extends DomainFact {

  String MILESTONE_APPLIED = "card.milestone-applied.v1";

  record CardCreated(Occurrence occurrence, String boardId, String columnId,
      long number, String title) implements CardFact {

    @Override
    public String type() {
      return "card.created.v1";
    }
  }

  record CardRetitled(Occurrence occurrence, String title)
      implements
        CardFact {

    @Override
    public String type() {
      return "card.retitled.v1";
    }
  }

  record CardDescriptionChanged(Occurrence occurrence) implements CardFact {

    @Override
    public String type() {
      return "card.description-changed.v1";
    }
  }

  /**
   * NOTE: na mesma coluna, {@code fromColumnId} e {@code toColumnId} são iguais.
   */
  record CardMoved(Occurrence occurrence, String fromColumnId,
      String toColumnId, String position) implements CardFact {

    @Override
    public String type() {
      return "card.moved.v1";
    }
  }

  /**
   * O cartão entrou numa coluna de limite flexível já cheia; {@code occupancy}
   * conta o cartão que entrou.
   */
  record WipLimitExceeded(Occurrence occurrence, String columnId,
      int occupancy, int limit) implements CardFact {

    @Override
    public String type() {
      return "card.wip-limit-exceeded.v1";
    }
  }

  /** O cartão passou a ser do tipo {@code typeId}, com os valores dele. */
  record CardTypeChanged(Occurrence occurrence, String typeId)
      implements
        CardFact {

    @Override
    public String type() {
      return "card.type-changed.v1";
    }
  }

  /** O cartão voltou ao tipo padrão, sem tipo do catálogo e sem valores. */
  record CardTypeCleared(Occurrence occurrence) implements CardFact {

    @Override
    public String type() {
      return "card.type-cleared.v1";
    }
  }

  /**
   * A etiqueta como estava no catálogo quando entrou no cartão ou saiu dele;
   * o nome fica no fato porque o catálogo pode renomeá-la ou removê-la depois.
   */
  record LabelRef(String labelId, String name) {

    static LabelRef of(Label label) {
      return new LabelRef(label.id().value(), label.name());
    }
  }

  record CardLabelsChanged(Occurrence occurrence, List<LabelRef> added,
      List<LabelRef> removed) implements CardFact {

    public CardLabelsChanged {
      added = List.copyOf(added);
      removed = List.copyOf(removed);
    }

    @Override
    public String type() {
      return "card.labels-changed.v1";
    }
  }

  /** NOTE: {@code due} é a data nova, {@code AAAA-MM-DD}. */
  record CardDueChanged(Occurrence occurrence, String due)
      implements
        CardFact {

    @Override
    public String type() {
      return "card.due-changed.v1";
    }
  }

  /** O cartão ficou sem prazo, e sem a marca de prazo cumprido. */
  record CardDueCleared(Occurrence occurrence) implements CardFact {

    @Override
    public String type() {
      return "card.due-cleared.v1";
    }
  }

  record CardDueCompleted(Occurrence occurrence) implements CardFact {

    @Override
    public String type() {
      return "card.due-completed.v1";
    }
  }

  record CardDueReopened(Occurrence occurrence) implements CardFact {

    @Override
    public String type() {
      return "card.due-reopened.v1";
    }
  }

  /**
   * A pessoa, pelo ID interno, passou a ser a responsável pelo cartão; o nome
   * dela no momento fica no fato, como o histórico do painel o mostra, porque
   * ela pode mudar de nome ou sair do workspace depois. Sem nome no
   * {@code access}, {@code name} é texto vazio.
   */
  record CardAssigned(Occurrence occurrence, String personId, String name)
      implements
        CardFact {

    @Override
    public String type() {
      return "card.assigned.v1";
    }
  }

  /** O cartão ficou sem responsável; {@code personId} é quem deixou de ser. */
  record CardUnassigned(Occurrence occurrence, String personId)
      implements
        CardFact {

    @Override
    public String type() {
      return "card.unassigned.v1";
    }
  }

  /**
   * O checklist ganhou, perdeu, marcou ou desmarcou um item; como o histórico
   * do painel, o fato leva o progresso, {@code done} de {@code total}.
   */
  record CardChecklistChanged(Occurrence occurrence, int done, int total)
      implements
        CardFact {

    @Override
    public String type() {
      return "card.checklist-changed.v1";
    }
  }

  /**
   * O anexo, arquivo ou link, que entrou no cartão; o fato leva o nome, que o
   * histórico do painel mostra, e não o conteúdo.
   */
  record AttachmentAdded(Occurrence occurrence, String attachmentId,
      String name) implements CardFact {

    @Override
    public String type() {
      return "card.attachment-added.v1";
    }
  }

  record AttachmentRemoved(Occurrence occurrence, String attachmentId,
      String name) implements CardFact {

    @Override
    public String type() {
      return "card.attachment-removed.v1";
    }
  }

  /**
   * Os campos que ganharam, perderam ou trocaram de valor; como a descrição,
   * o fato não leva os valores.
   */
  record CardFieldsChanged(Occurrence occurrence, List<String> fields)
      implements
        CardFact {

    public CardFieldsChanged {
      fields = List.copyOf(fields);
    }

    @Override
    public String type() {
      return "card.fields-changed.v1";
    }
  }

  /**
   * Outro cartão como estava quando o fato aconteceu; o título fica no fato
   * porque o histórico o mostra, e o cartão pode ser renomeado depois.
   */
  record CardRef(String cardId, String title) {

    static CardRef of(Card card) {
      return new CardRef(card.id().value(), card.title());
    }
  }

  /**
   * O cartão ganhou, trocou ou perdeu o pai; {@code from} é nulo quando ele
   * não tinha pai, e {@code to}, quando deixou de ter.
   */
  record CardParentChanged(Occurrence occurrence, CardRef from, CardRef to)
      implements
        CardFact {

    @Override
    public String type() {
      return "card.parent-changed.v1";
    }
  }

  /** {@code blocker} passou a bloquear o cartão. */
  record BlockerAdded(Occurrence occurrence, CardRef blocker)
      implements
        CardFact {

    @Override
    public String type() {
      return "card.blocker-added.v1";
    }
  }

  /** {@code blocker} deixou de bloquear o cartão. */
  record BlockerRemoved(Occurrence occurrence, CardRef blocker)
      implements
        CardFact {

    @Override
    public String type() {
      return "card.blocker-removed.v1";
    }
  }

  /**
   * O cartão da outra ponta de uma relação como estava quando o fato
   * aconteceu: o código e o título dele e o quadro em que está, com o nome,
   * porque o histórico os mostra e eles podem mudar depois.
   */
  record RelationRef(String cardId, String code, String title, String boardId,
      String boardName) {

    static RelationRef of(Card card, Board board) {
      return new RelationRef(card.id().value(), card.code(board.codePrefix()),
          card.title(), board.id().value(), board.name());
    }
  }

  /** O cartão passou a se relacionar com {@code related}, de outro quadro. */
  record RelationAdded(Occurrence occurrence, RelationRef related)
      implements
        CardFact {

    @Override
    public String type() {
      return "card.relation-added.v1";
    }
  }

  /** O cartão deixou de se relacionar com {@code related}. */
  record RelationRemoved(Occurrence occurrence, RelationRef related)
      implements
        CardFact {

    @Override
    public String type() {
      return "card.relation-removed.v1";
    }
  }

  /**
   * O item saiu do checklist do cartão e virou o cartão filho {@code child},
   * com o texto do item como título.
   */
  record ChecklistItemConverted(Occurrence occurrence, String itemId,
      String text, CardRef child) implements CardFact {

    @Override
    public String type() {
      return "card.checklist-item-converted.v1";
    }
  }

  /**
   * O cartão saiu das colunas, guardando a de onde saiu; {@code with} é o
   * cartão arquivado que o levou junto, nulo quando foi o próprio cartão.
   */
  record CardArchived(Occurrence occurrence, String columnId, CardRef with)
      implements
        CardFact {

    @Override
    public String type() {
      return "card.archived.v1";
    }
  }

  /**
   * O cartão voltou ao fim da coluna {@code columnId}; {@code with} é o cartão
   * restaurado que o trouxe junto, nulo quando foi o próprio cartão.
   */
  record CardRestored(Occurrence occurrence, String columnId, CardRef with)
      implements
        CardFact {

    @Override
    public String type() {
      return "card.restored.v1";
    }
  }

  /**
   * O cartão nasceu como cópia de {@code from}, cujo código era
   * {@code fromCode} no momento da cópia.
   */
  record CardCopied(Occurrence occurrence, CardRef from, String fromCode)
      implements
        CardFact {

    @Override
    public String type() {
      return "card.copied.v1";
    }
  }

  /**
   * O cartão reservou a execução {@code runId} e pediu ao {@code run} que a
   * inicie com o {@code run.start-requested.v1} de {@code packages/contracts}:
   * os marcos que o vínculo liga a uma coluna, o responsável do cartão
   * ({@code cardAssignee}), a ocorrência do evento que o criou
   * ({@code occurrenceId}) e o Início por onde ela começa ({@code start}).
   * Os três ficam fora do corpo quando faltam; sem {@code start}, o
   * {@code run} começa pelo único Início sem gatilho da versão.
   */
  record RunStartRequested(Occurrence occurrence, String runId, String cardId,
      String boardId, String bindingKey, int bindingVersion, String processId,
      int processVersion, List<String> milestones, String trigger,
      String cardAssignee, String occurrenceId, RunStartPoint start)
      implements
        CardFact {

    public RunStartRequested {
      milestones = List.copyOf(milestones);
    }

    /** O pedido de uma pessoa ou de uma automação, sem Início escolhido. */
    public RunStartRequested(Occurrence occurrence, String runId,
        String cardId, String boardId, String bindingKey, int bindingVersion,
        String processId, int processVersion, List<String> milestones,
        String trigger, String cardAssignee) {
      this(occurrence, runId, cardId, boardId, bindingKey, bindingVersion,
          processId, processVersion, milestones, trigger, cardAssignee, null,
          null);
    }

    /** O mesmo pedido sem os dados que o evento trouxe. */
    public RunStartRequested withoutEventData() {
      return new RunStartRequested(occurrence, runId, cardId, boardId,
          bindingKey, bindingVersion, processId, processVersion, milestones,
          trigger, cardAssignee, occurrenceId,
          start == null ? null : start.withoutValues());
    }

    @Override
    public String type() {
      return "run.start-requested.v1";
    }
  }

  /**
   * O cartão nasceu para executar a etapa de outro cartão: a tarefa, o dono e
   * a execução dele (só no histórico do filho, sem consumidor fora).
   */
  record StepDelegated(Occurrence occurrence, String taskId,
      String ownerCardId, String runId) implements CardFact {

    @Override
    public String type() {
      return "card.step-delegated.v1";
    }
  }

  /**
   * O cartão filho que executa uma etapa delegada foi levado por uma pessoa
   * para a coluna de conclusão, e o {@code board} pede ao {@code task} que
   * conclua a tarefa em nome dela: o comando
   * {@code task.completion-requested.v1} de {@code packages/contracts}.
   */
  record TaskCompletionRequested(Occurrence occurrence, String taskId,
      String runId, String cardId, String cardTitle) implements CardFact {

    @Override
    public String type() {
      return "task.completion-requested.v1";
    }
  }

  /**
   * O cartão filho deixou de executar a etapa delegada, porque a tarefa foi
   * decidida com a ação {@code action} (só no histórico do filho, sem
   * consumidor fora).
   */
  record StepReleased(Occurrence occurrence, String taskId, String runId,
      String action) implements CardFact {

    @Override
    public String type() {
      return "card.step-released.v1";
    }
  }

  /**
   * O cartão filho deixou de executar a etapa delegada sem a decisão da
   * tarefa, porque a execução dela acabou pela causa {@code cause} (só no
   * histórico do filho, sem consumidor fora).
   */
  record StepEnded(Occurrence occurrence, String taskId, String runId,
      String cause) implements CardFact {

    @Override
    public String type() {
      return "card.step-ended.v1";
    }
  }

  /**
   * A execução reservada no cartão acabou, pela causa que o {@code run}
   * informou, e o cartão ficou livre para outra.
   */
  record RunReleased(Occurrence occurrence, String runId, String cause)
      implements
        CardFact {

    @Override
    public String type() {
      return "card.run-released.v1";
    }
  }

  /**
   * A resposta do board à troca de reserva da migração, com {@code swapped} ou
   * {@code refused} e, na recusa, o motivo. É a confirmação do ponto sem volta.
   */
  record RunSwapped(Occurrence occurrence, String migrationId, String cardId,
      String fromRunId, String toRunId, String result, String reason)
      implements
        CardFact {

    public static final String SWAPPED = "swapped";
    public static final String REFUSED = "refused";

    public RunSwapped {
      Objects.requireNonNull(migrationId, "migrationId");
      Objects.requireNonNull(cardId, "cardId");
      Objects.requireNonNull(fromRunId, "fromRunId");
      Objects.requireNonNull(toRunId, "toRunId");
      Objects.requireNonNull(result, "result");
      if (SWAPPED.equals(result) == (reason != null)) {
        throw new IllegalArgumentException(
            "a troca tem motivo só quando é recusada: " + result);
      }
    }

    @Override
    public String type() {
      return "card.run-swapped.v1";
    }
  }

  /**
   * O cartão foi para a coluna do marco que a execução pediu, ou já estava
   * nela: a resposta ao {@code card.milestone-requested.v1}, com o resultado
   * {@code applied}.
   */
  record MilestoneApplied(Occurrence occurrence, String runId, String cardId,
      String milestone, String result, String columnId) implements CardFact {

    public static final String APPLIED = "applied";

    public MilestoneApplied {
      if (!APPLIED.equals(result)) {
        throw new IllegalArgumentException(
            "o marco aplicado tem o resultado applied: " + result);
      }
    }

    @Override
    public String type() {
      return MILESTONE_APPLIED;
    }
  }

  /**
   * O {@code board} recusou levar o cartão para a coluna do marco, com o
   * código da regra que recusou: a resposta ao
   * {@code card.milestone-requested.v1}, com o resultado {@code refused}.
   */
  record MilestoneRefused(Occurrence occurrence, String runId, String cardId,
      String milestone, String result, String columnId, String reason)
      implements
        CardFact {

    public static final String REFUSED = "refused";

    public MilestoneRefused {
      if (!REFUSED.equals(result)) {
        throw new IllegalArgumentException(
            "o marco recusado tem o resultado refused: " + result);
      }
      Objects.requireNonNull(reason, "reason");
    }

    @Override
    public String type() {
      return MILESTONE_APPLIED;
    }
  }

  /**
   * O cartão passou a esperar vaga na coluna do marco que a execução pediu,
   * cheia pelo limite rígido, até o prazo {@code deadline} (ADR 0042).
   */
  record CapacityWaitStarted(Occurrence occurrence, String runId,
      String milestone, String columnId, String deadline)
      implements
        CardFact {

    @Override
    public String type() {
      return "card.capacity-wait-started.v1";
    }
  }

  /**
   * Outro pedido da execução para a mesma coluna entrou na espera aberta, e
   * a resposta dele sai com a dos pedidos anteriores.
   */
  record CapacityWaitJoined(Occurrence occurrence, String runId,
      String milestone, String columnId) implements CardFact {

    @Override
    public String type() {
      return "card.capacity-wait-joined.v1";
    }
  }

  /** O prazo da espera venceu, e ela saiu da fila da coluna. */
  record CapacityWaitExpired(Occurrence occurrence, String runId,
      String milestone, String columnId) implements CardFact {

    @Override
    public String type() {
      return "card.capacity-wait-expired.v1";
    }
  }

  /** A espera vencida voltou ao fim da fila, com o prazo novo. */
  record CapacityWaitRetried(Occurrence occurrence, String runId,
      String milestone, String columnId, String deadline)
      implements
        CardFact {

    @Override
    public String type() {
      return "card.capacity-wait-retried.v1";
    }
  }

  /**
   * A espera acabou: {@code admitted}, {@code run_closed}, {@code superseded}
   * ou o código da regra que recusou a entrada (como {@code column_removed}).
   */
  record CapacityWaitEnded(Occurrence occurrence, String runId,
      String milestone, String columnId, String outcome)
      implements
        CardFact {

    @Override
    public String type() {
      return "card.capacity-wait-ended.v1";
    }
  }
}
