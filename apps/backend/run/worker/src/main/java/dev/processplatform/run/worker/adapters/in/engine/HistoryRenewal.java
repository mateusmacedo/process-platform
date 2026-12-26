package dev.processplatform.run.worker.adapters.in.engine;

import java.util.HashSet;
import java.util.Set;
import java.util.function.Consumer;

import org.slf4j.Logger;

import dev.processplatform.process.graph.domain.model.RunLevel;
import dev.processplatform.process.graph.domain.model.RunState;
import io.temporal.common.converter.GlobalDataConverter;
import io.temporal.workflow.Workflow;
import io.temporal.workflow.WorkflowInfo;

/**
 * O recomeço do histórico do workflow (ADR 0029): a execução longa fecha o
 * histórico que cresceu demais e segue noutro, com o mesmo {@code workflowId},
 * a partir da {@link RunContinuation}. Monta a entrada do histórico seguinte,
 * diz o que impede o recomeço, repõe o que veio do anterior e registra o
 * recomeço e a espera por ele.
 *
 * <p>
 * WHY: o Temporal encerra a execução com 51.200 eventos ou 50 MB de histórico,
 * e a borda que se repete chega lá sozinha.
 *
 * <p>
 * INVARIANT: roda na thread do {@link InterpreterWorkflow}, sem relógio, número
 * aleatório nem I/O; o replay refaz as mesmas escolhas. As linhas saem pelo
 * logger do workflow, que cala no replay, e nunca levam valores da execução.
 */
final class HistoryRenewal {

  static final String CHILD_OPEN = "há uma execução filha em andamento";
  static final String ACTIVITY_OPEN = "há uma atividade automática em"
      + " andamento";
  static final String MILESTONE_OPEN = "um marco espera a resposta do quadro";
  static final String STEP_RETAINED = "a pausa retém um passo até a retomada";
  static final String REQUEST_OPEN = "um pedido ainda está sendo atendido";
  static final String STATE_TOO_LARGE = "os dados da execução são grandes"
      + " demais para o recomeço";

  /**
   * O maior tamanho da entrada do histórico seguinte, em bytes.
   *
   * <p>
   * WHY: acima de 2 MB ({@code limit.blobSize.error}) a execução se perde: o
   * servidor a encerra ou, quando ele anuncia o limite, a tarefa falha e se
   * repete sem fim. A folga cobre o cabeçalho e as versões que o começo
   * carrega, para o histórico novo não nascer com a sugestão de recomeçar.
   */
  static final int LARGEST_INPUT = 1_572_864;

  // WHY: 80% dos limites em que o Temporal encerra a execução (51.200 eventos
  // e 50 MB). A folga de 10.240 eventos é para o que não se repete: decisões,
  // prazos e bordas que interrompem seguem gravando depois que a repetição
  // para.
  private static final long FULL_EVENTS = 40_960;
  private static final long FULL_BYTES = 40L * 1024 * 1024;

  private final Logger log;
  private final MessageExchange messages;
  private final BoundaryClocks clocks;
  private final ChildEscalations escalations;
  private final Set<String> told = new HashSet<>();
  private String operation;

  HistoryRenewal(Logger log, MessageExchange messages, BoundaryClocks clocks,
      ChildEscalations escalations) {
    this.log = log;
    this.messages = messages;
    this.clocks = clocks;
    this.escalations = escalations;
  }

  void identify(RunInput input) {
    operation = input.correlationId();
  }

  /** Se este histórico continua outro da mesma execução. */
  static boolean continuesAnother() {
    return Workflow.getInfo().getContinuedExecutionRunId().isPresent();
  }

  /** Se o histórico está perto do tamanho em que o Temporal o encerra. */
  static boolean isNearlyFull() {
    WorkflowInfo info = Workflow.getInfo();
    return isNearlyFull(info.getHistoryLength(), info.getHistorySize());
  }

  static boolean isNearlyFull(long events, long bytes) {
    return events >= FULL_EVENTS || bytes >= FULL_BYTES;
  }

  /**
   * A entrada do histórico seguinte: a mesma, com o que esta execução leva;
   * {@code filling} preenche o que só o workflow guarda.
   */
  RunInput inputOf(RunInput input, RunState state,
      Consumer<ContinuationDraft> filling) {
    ContinuationDraft draft = new ContinuationDraft();
    filling.accept(draft);
    return input.continuedWith(draft.numbered(numberOf(input) + 1, state,
        messages, clocks, escalations));
  }

  private static int numberOf(RunInput input) {
    return input.continuation() == null ? 0 : input.continuation().number();
  }

  /** Se a entrada cabe no comando que recomeça o histórico. */
  static boolean fits(RunInput next) {
    return sizeOf(next) <= LARGEST_INPUT;
  }

  static int sizeOf(RunInput next) {
    return GlobalDataConverter.get().toPayload(next).orElseThrow()
        .getSerializedSize();
  }

  /**
   * Fecha este histórico e recomeça no seguinte. WHY: sem opções, o SDK leva os
   * atributos de busca, a fila e os prazos de agora.
   */
  void renew(RunInput next) {
    WorkflowInfo info = Workflow.getInfo();
    String run = info.getWorkflowId();
    long events = info.getHistoryLength();
    long bytes = info.getHistorySize();
    int number = numberOf(next);
    int carried = sizeOf(next);
    log.info("Histórico recomeçado; a execução segue de onde estava run={}"
        + " continuação={} eventos={} bytes={} levados={} operação={}", run,
        number, events, bytes, carried, operation);
    Workflow.continueAsNew(next);
  }

  /**
   * Registra o que faz o recomeço esperar, uma vez por impedimento em cada
   * histórico, e não a cada passo.
   */
  void waitFor(String obstacle) {
    if (!told.add(obstacle)) {
      return;
    }
    WorkflowInfo info = Workflow.getInfo();
    String run = info.getWorkflowId();
    long events = info.getHistoryLength();
    log.info("Recomeço do histórico à espera de um ponto seguro run={}"
        + " impedimento={} eventos={} operação={}", run, obstacle, events,
        operation);
  }

  /** A repetição de um pedido que um histórico anterior já recebeu. */
  void repeated(String request) {
    String run = Workflow.getInfo().getWorkflowId();
    log.info("Pedido repetido depois do recomeço do histórico; nada muda run={}"
        + " pedido={} operação={}", run, request, operation);
  }

  /** A recusa da resolução que pede o recomeço enquanto algo o impede. */
  static String refusalOf(String obstacle) {
    return "O histórico ainda não pode recomeçar: " + obstacle + ".";
  }

  /** Entrega o que veio do histórico anterior; no primeiro, nada. */
  static void carriedBy(RunInput input, Consumer<RunContinuation> taking) {
    if (input.continuation() != null) {
      taking.accept(input.continuation());
    }
  }

  /** Repõe o que os colaboradores guardavam, com o plano já carregado. */
  void restore(RunContinuation carried, RunLevel plan) {
    messages.restore(carried.applied().messages(), plan, carried.state());
    clocks.restore(carried.clocks(), plan, carried.state());
    escalations.restore(carried.thrown());
  }
}
