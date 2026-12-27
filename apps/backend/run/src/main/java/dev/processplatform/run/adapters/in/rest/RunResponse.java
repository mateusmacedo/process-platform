package dev.processplatform.run.adapters.in.rest;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

import dev.processplatform.run.core.domain.model.Activation;
import dev.processplatform.run.core.domain.model.ArmedBoundary;
import dev.processplatform.run.core.domain.model.BoundaryCycle;
import dev.processplatform.run.core.domain.model.BoundaryRef;
import dev.processplatform.run.core.domain.model.Closing;
import dev.processplatform.run.core.domain.model.IncidentId;
import dev.processplatform.run.core.domain.model.Intervention;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.SignalListener;
import dev.processplatform.run.core.domain.model.SignalSubscription;
import dev.processplatform.run.core.domain.model.StartTaken;
import dev.processplatform.run.core.domain.model.StepStates;
import dev.processplatform.run.core.domain.model.TaskForm;
import dev.processplatform.run.core.domain.model.TaskId;
import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * NOTE: a execução como a API a mostra: o cartão, a versão do processo e do
 * vínculo, o ciclo de vida, as etapas em curso (com a tarefa, quando esperam
 * uma pessoa), o estado de cada etapa para o diagrama, o pedido de
 * intervenção que o motor ainda não cumpriu e o encerramento, com a causa e o
 * desfecho do Fim, e os dados do processo (o que cada etapa deixou para as
 * seguintes, na forma da simulação do {@code process}). A ficha do
 * interpretador e a revisão ficam fora, porque são do motor e da gravação;
 * {@code stepStates} e {@code data} são {@code null} até o primeiro passo do
 * workflow e nas execuções gravadas antes deles. {@code parentRunId} e
 * {@code parentActivationId}, a execução mãe e a ativação que iniciou a
 * filha (ADR 0043), são {@code null} na execução que não é filha.
 * {@code signalSubscriptions} são os sinais que a execução escuta, e
 * {@code messageSubscriptions}, as mensagens que ela espera; as duas são vazias
 * sem escuta e nas execuções gravadas antes delas. {@code correlationKeys} são
 * as chaves de correlação que a execução já tem (ADR 0057): a que só uma
 * mensagem preenche não aparece antes dela, e a calculada pelos dados do
 * processo aparece desde o início, sem valor enquanto o dado não existe.
 * {@code blockBoundaries} são as bordas armadas dos subprocessos desenhados por
 * dentro, que não são etapa em curso da leitura; as das outras atividades vêm
 * na ativação. {@code start} é o Início por onde a execução começou, e é
 * {@code null} quando ela começou no único sem gatilho, que ninguém escolheu, e
 * nas gravadas antes dele.
 */
public record RunResponse(String runId, String cardId, String boardId,
    String processId, int processVersion,
    @Schema(nullable = true) String processName, String bindingKey,
    int bindingVersion, List<String> milestones,
    @Schema(enumeration = {
        "column", "manual", "automation", "event"}) String trigger,
    String startedBy, String startedAt,
    @Schema(enumeration = {"active", "paused", "cancelling",
        "closed"}) String lifecycle,
    List<RunActivation> activations,
    List<RunSignalSubscription> signalSubscriptions,
    List<RunMessageSubscription> messageSubscriptions,
    List<RunCorrelationKey> correlationKeys,
    List<RunBoundary> blockBoundaries,
    @Schema(nullable = true) RunStepStates stepStates,
    @Schema(nullable = true) Map<String, RunStepData> data,
    @Schema(nullable = true) RunPending pending,
    @Schema(nullable = true) RunClosing closing,
    @Schema(nullable = true) String parentRunId,
    @Schema(nullable = true) String parentActivationId,
    @Schema(nullable = true) String migratedFrom,
    @Schema(nullable = true) String migratedTo,
    @Schema(nullable = true) RunStart start) {

  /**
   * O Início por onde a execução começou: o endereço e o nome no desenho, o que
   * o disparou ({@code none} no sem gatilho) e, na mensagem e no sinal, o nome
   * do evento. NOTE: os valores que o evento trouxe estão em {@code data}.
   */
  public record RunStart(String step, String stepName,
      @Schema(enumeration = {
          "none", "timer", "signal", "message"}) String kind,
      @Schema(nullable = true) String eventName) {
  }

  /**
   * O estado de cada etapa alcançada, pelo endereço dela no desenho
   * ({@code active}, {@code waiting} numa junção, ou {@code done}), as saídas
   * percorridas ({@code <endereço>:<saída>}) e o andamento de cada etapa que
   * repete com contagem em curso ({@code progress}, pelo endereço: no Laço,
   * as passagens contadas e o máximo), na forma da simulação do
   * {@code process}.
   */
  public record RunStepStates(Map<String, String> states,
      List<String> takenExits, Map<String, RunProgress> progress) {
  }

  /** O andamento de uma etapa que repete: o feito e o total. */
  public record RunProgress(int done, int total) {
  }

  /**
   * O que uma etapa deixou, pelo endereço dela: os valores pela chave do dado
   * (texto, número, verdadeiro e falso ou, no campo de lista, a lista de
   * textos ou números), o nome da saída seguida, a observação de quem agiu e
   * as entradas que o subprocesso recebeu; {@code uncheckedFields}, as chaves
   * dos campos que passaram sem a conferência da API (ADR 0054).
   */
  public record RunStepData(Map<String, Object> values,
      @Schema(nullable = true) String exit,
      @Schema(nullable = true) String note, Map<String, Object> inputs,
      @JsonInclude(JsonInclude.Include.NON_EMPTY) List<String> uncheckedFields) {
  }

  /**
   * A etapa em curso, pelo id da ativação: a tarefa de uma pessoa, a espera
   * de um marco, o temporizador, que espera o relógio sem tarefa, a espera
   * por evento, que espera um sinal sem tarefa (ADR 0043), ou a etapa que
   * espera uma mensagem declarada ({@code message}, ADR 0057), com o nome dela
   * em {@code messageSubscriptions}; na tarefa de um item de um "para cada", o
   * item ({@code index}, a partir de zero, e {@code value}); no temporizador, e
   * na espera por sinal ou por mensagem com prazo, o instante em que vence
   * ({@code dueAt}); na espera por sinal, o evento aguardado
   * ({@code eventName}), que falta quando o desenho não o define;
   * na etapa parada num incidente ({@code incident}), o id dele
   * ({@code incidentId}); na etapa que espera a execução filha
   * ({@code child}), o id dela ({@code childRunId}); na tarefa que desfaz
   * uma etapa concluída da execução cancelada (ADR 0043), o endereço da etapa
   * desfeita ({@code compensationOf}); na etapa que espera a atividade que o
   * worker executa ({@code activity}, ADR 0044), o título dela
   * ({@code activityTitle}). {@code adHoc} diz que a tarefa é avulsa: quem
   * conduz a execução a pediu, e ela não tem etapa no desenho.
   * {@code repetition}, a instância, só aparece na tarefa da etapa que se
   * repete. {@code boundaries} são os eventos de borda que escutam por ela
   * agora.
   */
  public record RunActivation(String activationId,
      @Schema(nullable = true) String taskId, String step, String stepName,
      @Schema(enumeration = {
          "person", "milestone", "time", "signal", "message", "incident",
          "child", "activity"}) String waiting,
      @Schema(nullable = true) String milestone,
      @Schema(nullable = true) RunItem item,
      @Schema(nullable = true, format = "date-time") String dueAt,
      @Schema(nullable = true) String eventName,
      @Schema(nullable = true) String incidentId,
      @Schema(nullable = true) String childRunId,
      @Schema(nullable = true) String compensationOf,
      @Schema(nullable = true) String activityTitle, boolean adHoc,
      @JsonInclude(JsonInclude.Include.NON_NULL) RunRepetitionResponse repetition,
      List<RunBoundary> boundaries) {
  }

  /**
   * Um evento de borda armado: a etapa a que ele está preso, o id e o nome dele
   * no desenho, o gatilho, se interrompe a atividade e, no que é por tempo, o
   * instante em que vence ({@code dueAt}). O que já disparou por tempo sai da
   * lista, a não ser que se repita: {@code occurrence} é a ocorrência que o
   * relógio espera, a partir de 1, e {@code occurrences}, quantas são, nulo no
   * que se repete sem fim. Os dois são nulos no que dispara uma vez só.
   *
   * <p>
   * NOTE: o "para cada" é uma atividade só, e as bordas dele vêm na ativação do
   * item aberto mais antigo, e não na de cada item.
   */
  public record RunBoundary(String step, String id, String name,
      @Schema(enumeration = {
          "timer", "message", "signal", "error",
          "escalation"}) String trigger,
      boolean interrupting,
      @Schema(nullable = true, format = "date-time") String dueAt,
      @Schema(nullable = true) Integer occurrence,
      @Schema(nullable = true) Integer occurrences) {
  }

  /** O item de um "para cada": a posição e o valor, texto ou número. */
  public record RunItem(int index, Object value) {
  }

  /**
   * Um sinal que uma ativação escuta: a espera da própria etapa ou, com
   * {@code exception}, a borda presa a ela; sem {@code signalName}, qualquer
   * sinal.
   *
   * <p>
   * NOTE: fica na execução, e não em {@link RunActivation}, porque o
   * subprocesso embutido escuta pelas bordas e não é uma etapa em curso da
   * leitura; {@code step} é o endereço da etapa no desenho nos dois casos.
   */
  public record RunSignalSubscription(String activationId, String step,
      String stepName,
      @Schema(nullable = true,
          description = "O nome do sinal; nulo na captura de qualquer"
              + " sinal") String signalName,
      @Schema(nullable = true) RunStepException exception) {
  }

  /**
   * Uma mensagem que uma ativação espera: a própria etapa ou, com
   * {@code exception}, a borda presa a ela. É a esta ativação que o
   * {@code POST .../messages} endereça a mensagem.
   */
  public record RunMessageSubscription(String activationId, String step,
      String stepName, String messageName,
      @Schema(nullable = true) RunStepException exception) {
  }

  /**
   * O valor de uma chave de correlação na execução: {@code key} é o id dela nas
   * definições da versão, e {@code values}, o valor de cada propriedade, pelo
   * id. Com {@code missing}, os nomes das propriedades que não puderam ser
   * calculadas, a chave não tem valor, e a execução só recebe a mensagem
   * endereçada a uma ativação; na chave que vem dos dados do processo, isso
   * muda quando o dado passa a existir.
   */
  public record RunCorrelationKey(String key, Map<String, Object> values,
      @Schema(description = "Os nomes das propriedades que ainda não têm"
          + " valor") List<String> missing) {
  }

  /**
   * A borda presa à etapa: o id do nó, o nome e se acioná-la interrompe a
   * etapa.
   */
  public record RunStepException(String id, String name,
      boolean interrupting) {
  }

  /** O pedido de cancelar, pausar ou retomar que o motor ainda não cumpriu. */
  public record RunPending(
      @Schema(enumeration = {
          "cancel", "pause", "resume"}) String kind,
      String requestedBy, @Schema(nullable = true) String reason,
      String requestedAt) {
  }

  /**
   * O encerramento: a causa, o desfecho do Fim, o motivo e o Fim de término,
   * quando foi um que a encerrou.
   */
  public record RunClosing(
      @Schema(enumeration = {
          "completed", "cancelled", "failed", "migrated"}) String cause,
      @Schema(nullable = true) RunOutcome outcome,
      @Schema(nullable = true) String reason, String closedAt,
      @Schema(nullable = true) RunTermination termination) {
  }

  /** O Fim de término que encerrou a execução inteira. */
  public record RunTermination(String step, String name) {
  }

  /** O desfecho do Fim em que a execução concluída terminou. */
  public record RunOutcome(
      @Schema(enumeration = {
          "completed", "rejected", "cancelled", "expired",
          "other"}) String kind,
      String label) {
  }

  static RunResponse of(ProcessRun run) {
    return new RunResponse(run.id().value(), run.card().value(),
        run.board().value(), run.process().processId(),
        run.process().version(), run.processName().orElse(null),
        run.binding().key(), run.binding().version(), run.milestones(),
        run.trigger().value(), run.startedBy().value(),
        run.startedAt().toString(), run.lifecycle().value(),
        activationsOf(run), signalSubscriptionsOf(run),
        messageSubscriptionsOf(run), correlationKeysOf(run),
        blockBoundariesOf(run),
        run.steps().map(RunResponse::stepStatesOf).orElse(null),
        run.steps().map(RunResponse::dataOf).orElse(null),
        run.pending().map(RunResponse::pendingOf).orElse(null),
        run.closing().map(RunResponse::closingOf).orElse(null),
        run.parent().map(parent -> parent.run().value()).orElse(null),
        run.parent().map(parent -> parent.activation().value())
            .orElse(null),
        run.migratedFrom().map(RunId::value).orElse(null),
        run.migratedTo().map(RunId::value).orElse(null),
        run.start().map(RunResponse::startOf).orElse(null));
  }

  private static RunStart startOf(StartTaken start) {
    return new RunStart(start.step(), start.stepName(),
        start.trigger().orElse("none"), start.eventName().orElse(null));
  }

  private static List<RunActivation> activationsOf(ProcessRun run) {
    List<RunActivation> activations = new ArrayList<>();
    for (Activation activation : run.activations()) {
      boolean person = activation.waiting() == Activation.Waiting.PERSON;
      activations.add(new RunActivation(activation.id().value(),
          person ? TaskId.of(run.id(), activation.id()).value() : null,
          activation.step(), activation.stepName(),
          activation.waiting().name().toLowerCase(Locale.ROOT),
          activation.milestone().orElse(null),
          activation.item()
              .map(item -> new RunItem(item.index(), item.value()))
              .orElse(null),
          activation.dueAt().map(Instant::toString).orElse(null),
          activation.eventName().orElse(null),
          activation.incident().map(IncidentId::value).orElse(null),
          activation.childRun().map(RunId::value).orElse(null),
          activation.compensationOf().orElse(null),
          activation.activityTitle().orElse(null), activation.isAdHoc(),
          activation.repetition().map(RunRepetitionResponse::of)
              .orElse(null),
          ArmedBoundary.of(activation.id(), run.boundaries()).stream()
              .map(RunResponse::boundaryOf).toList()));
    }
    return activations;
  }

  private static List<RunBoundary> blockBoundariesOf(ProcessRun run) {
    return run.boundaries().stream()
        .filter(armed -> armed.activation().isEmpty())
        .map(RunResponse::boundaryOf).toList();
  }

  private static RunBoundary boundaryOf(ArmedBoundary armed) {
    BoundaryRef boundary = armed.boundary();
    return new RunBoundary(armed.step(), boundary.id(), boundary.name(),
        boundary.trigger(), armed.interrupting(),
        armed.dueAt().map(Instant::toString).orElse(null),
        armed.cycle().map(BoundaryCycle::occurrence).orElse(null),
        armed.occurrences().orElse(null));
  }

  private static List<RunSignalSubscription> signalSubscriptionsOf(
      ProcessRun run) {
    List<RunSignalSubscription> subscriptions = new ArrayList<>();
    for (SignalListener listener : run.listening().current()) {
      SignalSubscription subscription = listener.subscription();
      subscriptions.add(new RunSignalSubscription(subscription.token(),
          subscription.step(), listener.stepName(), subscription.signal(),
          exceptionOf(listener.exception())));
    }
    return subscriptions;
  }

  private static List<RunMessageSubscription> messageSubscriptionsOf(
      ProcessRun run) {
    return run.messages().current().stream()
        .map(listener -> new RunMessageSubscription(
            listener.subscription().token(), listener.subscription().step(),
            listener.stepName(), listener.subscription().message(),
            exceptionOf(listener.exception())))
        .toList();
  }

  private static List<RunCorrelationKey> correlationKeysOf(ProcessRun run) {
    return run.correlationKeys().stream()
        .map(value -> new RunCorrelationKey(value.key(), value.values(),
            value.failed()))
        .toList();
  }

  private static RunStepException exceptionOf(
      Optional<TaskForm.ExceptionOption> boundary) {
    return boundary.map(exception -> new RunStepException(exception.id(),
        exception.name(), exception.interrupting())).orElse(null);
  }

  private static RunStepStates stepStatesOf(StepStates steps) {
    Map<String, String> states = new LinkedHashMap<>();
    for (Map.Entry<String, StepStates.State> entry : steps.states()
        .entrySet()) {
      states.put(entry.getKey(), entry.getValue().value());
    }
    Map<String, RunProgress> progress = new LinkedHashMap<>();
    steps.progress().forEach((step, counted) -> progress.put(step,
        new RunProgress(counted.done(), counted.total())));
    return new RunStepStates(states, steps.takenExits(), progress);
  }

  private static Map<String, RunStepData> dataOf(StepStates steps) {
    Map<String, RunStepData> data = new LinkedHashMap<>();
    for (Map.Entry<String, StepStates.StepData> entry : steps.data()
        .entrySet()) {
      StepStates.StepData stepData = entry.getValue();
      data.put(entry.getKey(), new RunStepData(stepData.values(),
          stepData.exit().orElse(null), stepData.note().orElse(null),
          stepData.inputs(), stepData.uncheckedFields()));
    }
    return data;
  }

  private static RunPending pendingOf(Intervention pending) {
    return new RunPending(pending.kind().name().toLowerCase(Locale.ROOT),
        pending.by().value(), pending.reason().orElse(null),
        pending.at().toString());
  }

  private static RunClosing closingOf(Closing closing) {
    return new RunClosing(closing.cause().value(), closing.outcome()
        .map(outcome -> new RunOutcome(outcome.kind().value(),
            outcome.label()))
        .orElse(null), closing.reason().orElse(null),
        closing.at().toString(),
        closing.termination()
            .map(by -> new RunTermination(by.step(), by.name()))
            .orElse(null));
  }
}
