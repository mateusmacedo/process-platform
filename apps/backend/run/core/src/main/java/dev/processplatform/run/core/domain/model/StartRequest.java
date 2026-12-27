package dev.processplatform.run.core.domain.model;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import dev.processplatform.process.graph.domain.model.StartPoint;

/**
 * O pedido de início que o {@code board} grava ao reservar a execução no
 * cartão ({@code run.start-requested.v1}): a execução reservada, o cartão e o
 * quadro, o vínculo e a versão do processo que ele fixou, as chaves dos
 * marcos que o vínculo liga a uma coluna, sem repetição, o responsável do
 * cartão no momento do pedido, quando o cartão tem um, e o Início por onde a
 * execução começa: o que o vínculo escolheu ou o do evento que ocorreu.
 */
public record StartRequest(WorkspaceId workspace, RunId run, CardId card,
    BoardId board, BindingRef binding, ProcessRef process,
    List<String> milestones, Trigger trigger,
    Optional<PersonId> cardAssignee, CausalChain chain, StartPoint start) {

  /** O pedido sem Início escolhido: vale o único sem gatilho do processo. */
  public StartRequest(WorkspaceId workspace, RunId run, CardId card,
      BoardId board, BindingRef binding, ProcessRef process,
      List<String> milestones, Trigger trigger,
      Optional<PersonId> cardAssignee, CausalChain chain) {
    this(workspace, run, card, board, binding, process, milestones, trigger,
        cardAssignee, chain, StartPoint.unchosen());
  }

  /** O pedido de uma pessoa, sem cadeia de automações. */
  public StartRequest(WorkspaceId workspace, RunId run, CardId card,
      BoardId board, BindingRef binding, ProcessRef process,
      List<String> milestones, Trigger trigger,
      Optional<PersonId> cardAssignee) {
    this(workspace, run, card, board, binding, process, milestones, trigger,
        cardAssignee, CausalChain.person());
  }

  public StartRequest {
    Objects.requireNonNull(workspace, "workspace");
    Objects.requireNonNull(run, "run");
    Objects.requireNonNull(card, "card");
    Objects.requireNonNull(board, "board");
    Objects.requireNonNull(binding, "binding");
    Objects.requireNonNull(process, "process");
    for (String milestone : milestones) {
      Texts.require(milestone, "a chave do marco");
    }
    milestones = List.copyOf(new LinkedHashSet<>(milestones));
    Objects.requireNonNull(trigger, "trigger");
    Objects.requireNonNull(cardAssignee, "cardAssignee");
    Objects.requireNonNull(start, "start");
  }
}
