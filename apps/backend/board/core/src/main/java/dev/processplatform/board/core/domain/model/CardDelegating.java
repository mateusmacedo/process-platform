package dev.processplatform.board.core.domain.model;

import java.util.Optional;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.domain.model.CardFact.StepDelegated;
import dev.processplatform.board.core.domain.model.CardFact.StepEnded;
import dev.processplatform.board.core.domain.model.CardFact.StepReleased;
import dev.processplatform.board.core.domain.model.CardFact.TaskCompletionRequested;

/**
 * A delegação de uma etapa do processo do cartão dono a um cartão filho novo,
 * que a executa: a tarefa precisa estar aberta, ser do dono e da execução
 * reservada nele, e não estar com outro filho. Agir no filho resolve a tarefa
 * pela rota do {@code task}; a pessoa que leva o filho para a conclusão pede
 * ao {@code task} que conclua a tarefa, e a decisão da tarefa leva o filho
 * para a conclusão (concluir ou escolher) e desfaz o elo dele com a etapa.
 */
public final class CardDelegating {

  public static final String UNNAMED_STEP = "Etapa do processo";

  private CardDelegating() {
  }

  /**
   * Confere a tarefa que a pessoa quer delegar a partir do cartão dono. A de
   * outro cartão é {@code not_found}, para não dizer que ela existe; a da
   * execução pausada é {@code run_paused}; a decidida, superada, fechada ou
   * de uma execução que já acabou é {@code task_closed}.
   */
  public static void requireDelegable(ProcessTask task, Card owner) {
    if (!task.card().equals(owner.id())) {
      throw BoardError.notFound("Tarefa não encontrada neste cartão");
    }
    if (task.state() == TaskState.BLOCKED) {
      throw BoardError.runPaused("A execução do cartão " + owner.title()
          + " está pausada: retome-a antes de delegar a etapa.");
    }
    boolean ofCurrentRun = owner.run()
        .map(reservation -> reservation.run().equals(task.run()))
        .orElse(false);
    if (task.state() != TaskState.OPEN || !ofCurrentRun) {
      throw BoardError.taskClosed("A etapa " + titleOf(task)
          + " já foi decidida ou fechada: não há o que delegar.");
    }
  }

  /**
   * Recusa com {@code task_delegated} a tarefa que outro filho ainda
   * executa: o filho do índice da tarefa, vivo e com o elo dela.
   */
  public static void requireFree(TaskId task, Card holder) {
    if (holds(holder, task)) {
      throw BoardError.taskDelegated(Card.THE_CARD + holder.title()
          + " já executa esta etapa: arquive-o para delegar a etapa de novo.");
    }
  }

  /** Diz se o cartão, vivo, ainda executa a etapa da tarefa. */
  public static boolean holds(Card card, TaskId task) {
    return card != null && !card.isArchived() && card.executing()
        .map(delegation -> delegation.holds(task)).orElse(false);
  }

  /**
   * Diz se o cartão, vivo, ainda espera a decisão da tarefa: a execução pode
   * ter acabado antes de ela chegar.
   */
  public static boolean awaitsDecision(Card card, TaskId task) {
    return card != null && !card.isArchived() && card.delegation()
        .map(delegation -> delegation.holds(task)).orElse(false);
  }

  /** O título do filho: o nome da etapa, ou um nome genérico sem ele. */
  public static String titleOf(ProcessTask task) {
    String name = task.stepName().strip();
    if (name.isEmpty()) {
      return UNNAMED_STEP;
    }
    if (name.length() > Card.TITLE_MAX_LENGTH) {
      return name.substring(0, Card.TITLE_MAX_LENGTH);
    }
    return name;
  }

  /** O filho recém-nascido com o elo da etapa e o fato da delegação. */
  public static Change<Card> delegate(Change<Card> born, ProcessTask task,
      Authorship by) {
    return born.andThen(child -> {
      StepDelegation delegation = new StepDelegation(task.id(), task.card(),
          task.run());
      return Change.of(child.withDelegation(Optional.of(delegation)),
          new StepDelegated(by.occurrence(child.id().value()),
              task.id().value(), task.card().value(), task.run().value()));
    });
  }

  /**
   * O movimento do filho para a conclusão, feito por uma pessoa, com o pedido
   * de conclusão da tarefa em nome dela: só com a tarefa aberta, do elo, que
   * não pede dados. Pede {@code tasks:complete}, como a rota do {@code task}.
   */
  public static CardMove requestCompletion(CardMove move,
      Optional<ProcessTask> task, WorkspaceGrants granted, Authorship by) {
    Card child = move.card().state();
    Optional<StepDelegation> delegation = child.executing();
    boolean concludes = !move.isEmpty() && task.isPresent()
        && delegation.isPresent() && concludes(task.get(), delegation.get());
    if (!concludes) {
      return move;
    }
    granted.require(BoardPermission.COMPLETE_TASKS);
    StepDelegation step = delegation.get();
    return move.andThen(card -> Change.of(card,
        new TaskCompletionRequested(by.occurrence(card.id().value()),
            step.task().value(), step.run().value(), card.id().value(),
            card.title())));
  }

  /**
   * O cartão filho sem o elo da etapa, porque a tarefa foi decidida; o
   * cartão que já não executa a tarefa fica como está.
   */
  public static Change<Card> release(Card child, TaskId task,
      TaskAction action, Authorship by) {
    Optional<StepDelegation> delegation = child.delegation()
        .filter(held -> held.holds(task));
    if (delegation.isEmpty()) {
      return Change.none(child);
    }
    return Change.of(child.withDelegation(Optional.empty()),
        new StepReleased(by.occurrence(child.id().value()), task.value(),
            delegation.get().run().value(), action.value()));
  }

  /**
   * O cartão filho sem o elo da etapa, porque a execução dela acabou sem a
   * decisão da tarefa; o cartão que não executa etapa daquela execução fica
   * como está (o que saiu do quadro já perdeu o elo no arquivamento).
   */
  public static Change<Card> endWithRun(Card child, RunId run, RunCause cause,
      Authorship by) {
    Optional<StepDelegation> delegation = child.executing()
        .filter(held -> held.run().equals(run));
    if (delegation.isEmpty()) {
      return Change.none(child);
    }
    return Change.of(
        child.withDelegation(delegation.map(StepDelegation::endedWithRun)),
        new StepEnded(by.occurrence(child.id().value()),
            delegation.get().task().value(), run.value(), cause.value()));
  }

  private static boolean concludes(ProcessTask task,
      StepDelegation delegation) {
    return task.state() == TaskState.OPEN && !task.needsInput()
        && delegation.holds(task.id()) && delegation.run().equals(task.run());
  }
}
