package dev.processplatform.run.worker.adapters.in.engine;

import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonInclude;

import dev.processplatform.process.graph.domain.model.CaughtByCaller;
import dev.processplatform.process.graph.domain.model.ResumeEntry;
import dev.processplatform.process.graph.domain.model.RunStepData;

/**
 * A entrada do workflow interpretador (ADR 0029 e ADR 0040): a execução, a
 * versão do grafo que ela segue, as chaves dos marcos que o vínculo liga a uma
 * coluna, o pedido de início, cujo {@code eventId} é a causa das
 * primeiras mensagens e cuja correlação acompanha todas, e o responsável do
 * cartão no pedido.
 *
 * <p>
 * NOTE: {@code cardAssignee} é o id interno da pessoa, e falta
 * ({@code null}) no cartão sem responsável e no histórico de um workflow
 * anterior a ele. {@code depth} é quantas execuções mães a execução tem (a
 * filha de uma raiz tem 1, ADR 0043), e falta na raiz e no histórico anterior
 * a ele. {@code startedBy} é o id interno da pessoa que iniciou a execução
 * (a filha herda o da mãe), a origem que a atividade do worker Go registra
 * (ADR 0044); falta quando o sistema a iniciou e no histórico anterior a ele.
 * {@code resume} é a entrada de retomada da migração, que faz a execução
 * começar numa etapa de espera; falta nas execuções que começam no Início e
 * no histórico anterior a ele. {@code caught} é o que a cadeia de chamada da
 * filha captura de erro, para a falha de atividade sem captura subir só quando
 * alguém acima a trata; falta ({@code null}) nas execuções que não são filhas e
 * no histórico anterior a ele. {@code continuation} é o que veio do histórico
 * que a execução fechou para recomeçar ({@link HistoryRenewal}); falta no
 * primeiro histórico e no gravado antes dele. {@code start} é o Início que o
 * pedido traz, e falta quando ninguém escolheu um. {@code inputs} são as
 * entradas que a chamada mandou à filha, e faltam fora de uma filha e no
 * histórico anterior a elas.
 */
public record RunInput(String workspaceId, String runId, String processId,
    int processVersion, List<String> milestones, String cause,
    String correlationId, String cardAssignee, Integer depth,
    String startedBy, ResumeEntry resume, CaughtByCaller caught,
    @JsonInclude(JsonInclude.Include.NON_NULL) RunContinuation continuation,
    @JsonInclude(JsonInclude.Include.NON_NULL) StartInput start,
    @JsonInclude(JsonInclude.Include.NON_NULL) Map<String, Object> inputs)
    implements
      CorrelatedInput {

  public RunInput {
    milestones = List.copyOf(milestones);
  }

  /** A entrada sem o Início escolhido e sem as entradas de uma chamada. */
  public RunInput(String workspaceId, String runId, String processId,
      int processVersion, List<String> milestones, String cause,
      String correlationId, String cardAssignee, Integer depth,
      String startedBy, ResumeEntry resume, CaughtByCaller caught,
      RunContinuation continuation) {
    this(workspaceId, runId, processId, processVersion, milestones, cause,
        correlationId, cardAssignee, depth, startedBy, resume, caught,
        continuation, null, null);
  }

  /** A entrada do primeiro histórico da execução. */
  public RunInput(String workspaceId, String runId, String processId,
      int processVersion, List<String> milestones, String cause,
      String correlationId, String cardAssignee, Integer depth,
      String startedBy, ResumeEntry resume, CaughtByCaller caught) {
    this(workspaceId, runId, processId, processVersion, milestones, cause,
        correlationId, cardAssignee, depth, startedBy, resume, caught, null);
  }

  /** A entrada de quem não é filha. */
  public RunInput(String workspaceId, String runId, String processId,
      int processVersion, List<String> milestones, String cause,
      String correlationId, String cardAssignee, Integer depth,
      String startedBy, ResumeEntry resume) {
    this(workspaceId, runId, processId, processVersion, milestones, cause,
        correlationId, cardAssignee, depth, startedBy, resume, null);
  }

  /** A entrada que começa no Início, sem retomada. */
  public RunInput(String workspaceId, String runId, String processId,
      int processVersion, List<String> milestones, String cause,
      String correlationId, String cardAssignee, Integer depth,
      String startedBy) {
    this(workspaceId, runId, processId, processVersion, milestones, cause,
        correlationId, cardAssignee, depth, startedBy, (ResumeEntry) null);
  }

  /** A entrada sem a pessoa que iniciou a execução. */
  public RunInput(String workspaceId, String runId, String processId,
      int processVersion, List<String> milestones, String cause,
      String correlationId, String cardAssignee, Integer depth) {
    this(workspaceId, runId, processId, processVersion, milestones, cause,
        correlationId, cardAssignee, depth, null);
  }

  /** A mesma entrada, com o Início que o pedido traz. */
  public RunInput startingAt(StartInput point) {
    return new RunInput(workspaceId, runId, processId, processVersion,
        milestones, cause, correlationId, cardAssignee, depth, startedBy,
        resume, caught, continuation, point, inputs);
  }

  /** A mesma entrada, com o que a etapa que chama a filha calculou para ela. */
  RunInput calledWith(RunStepData step) {
    return new RunInput(workspaceId, runId, processId, processVersion,
        milestones, cause, correlationId, cardAssignee, depth, startedBy,
        resume, caught, continuation, start,
        step == null ? Map.of() : step.inputs());
  }

  /**
   * A entrada do histórico seguinte da mesma execução. NOTE: a retomada da
   * migração e o Início não vão, porque só valem para o primeiro passo; as
   * entradas da chamada vão, porque o plano é carregado de novo com elas.
   */
  RunInput continuedWith(RunContinuation carried) {
    return new RunInput(workspaceId, runId, processId, processVersion,
        milestones, cause, correlationId, cardAssignee, depth, startedBy, null,
        caught, carried, null, inputs);
  }

  /** O que captura quem chamou; fora de uma filha, nada. */
  public CaughtByCaller caughtByCaller() {
    return caught == null ? CaughtByCaller.NONE : caught;
  }

  /** Quantas execuções mães a execução tem; a raiz não tem nenhuma. */
  public int levels() {
    return depth == null ? 0 : depth;
  }
}
