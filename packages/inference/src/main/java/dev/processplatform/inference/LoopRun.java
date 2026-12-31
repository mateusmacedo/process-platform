package dev.processplatform.inference;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import dev.processplatform.inference.domain.model.Admission;
import dev.processplatform.inference.domain.model.InferenceEvent;
import dev.processplatform.inference.domain.model.InferenceEvent.ToolRequested;
import dev.processplatform.inference.domain.model.InferenceEvent.TurnEnded;
import dev.processplatform.inference.domain.model.InferenceUsage;
import dev.processplatform.inference.domain.model.LoopEnd;
import dev.processplatform.inference.domain.model.LoopLimits;
import dev.processplatform.inference.domain.model.LoopOutcome;
import dev.processplatform.inference.domain.model.LoopReport;
import dev.processplatform.inference.domain.model.PastTurn;
import dev.processplatform.inference.domain.model.ToolDefinition;
import dev.processplatform.inference.domain.model.ToolExchange;
import dev.processplatform.inference.domain.model.TurnRequest;
import dev.processplatform.inference.domain.model.TurnStatus;
import dev.processplatform.inference.domain.port.out.TurnGate;
import dev.processplatform.inference.domain.port.out.TurnInference;
import io.smallrye.mutiny.Uni;

/**
 * Uma execução do laço: o histórico, as contas e o relatório dela.
 *
 * <p>
 * WHY: a reserva de uma volta só é liquidada com o fim que o fornecedor
 * informou. Qualquer outro desfecho não prova que nada foi gerado, e o teto continua
 * contado.
 */
final class LoopRun {

  private static final String NO_REASON = "";

  private final TurnInference inference;
  private final Map<String, RegisteredTool> tools;
  private final ToolAnswering answering;
  private final TurnGate gate;
  private final LoopLimits limits;
  private final TurnRequest asked;
  private final List<PastTurn> history;
  private InferenceUsage usage = InferenceUsage.NONE;
  private TurnStatus lastStatus = TurnStatus.COMPLETED;
  private Duration retryAfter = Duration.ZERO;
  private int turns;

  LoopRun(TurnInference inference, Map<String, RegisteredTool> tools,
      TurnGate gate, LoopLimits limits, TurnRequest asked) {
    this.inference = inference;
    this.tools = tools;
    this.gate = gate;
    this.answering = new ToolAnswering(tools, gate, limits);
    this.limits = limits;
    this.asked = asked;
    this.history = new ArrayList<>(asked.history());
  }

  Uni<LoopOutcome> nextTurn() {
    if (turns >= limits.turns()) {
      return report(new Stop(LoopEnd.TURN_LIMIT, NO_REASON));
    }
    TurnRequest request = turnRequest();
    int number = history.size() + 1;
    return gate
        .admitTurn(request, number, inference.maxCostMicros(request))
        .flatMap(admission -> admission.isAdmitted()
            ? send(request, number)
            : report(denial(admission)));
  }

  private TurnRequest turnRequest() {
    List<ToolDefinition> offered = tools.values().stream()
        .map(RegisteredTool::definition).toList();
    return new TurnRequest(asked.provider(), asked.instructions(),
        asked.input(), offered, history, asked.maxOutputTokens(),
        asked.timeout());
  }

  private Uni<LoopOutcome> send(TurnRequest request, int number) {
    turns++;
    OpenTurn open = new OpenTurn();
    return Uni.combine().any()
        .of(List.of(interruption(open), answerUnlessInterrupted(request, open)))
        .flatMap(stop -> stop == null
            ? close(number, open)
            : interrupted(stop, open));
  }

  // WHY: as recusas que encerram o laço dizem o motivo dele a quem o chamou; a
  // volta interrompida por parada continua fora das trocas.
  private Uni<LoopOutcome> interrupted(Stop stop, OpenTurn open) {
    if (stop.end() == LoopEnd.REPEATED_REFUSALS) {
      history.add(new PastTurn(open.exchanges));
    }
    return report(stop);
  }

  private Uni<Stop> interruption(OpenTurn open) {
    return gate.interrupted().map(LoopRun::denial)
        .invoke(() -> open.interrupted = true);
  }

  // WHY: a corrida assina os dois lados antes de decidir. Sem esta conferência,
  // a volta seria pedida e entregaria partes com a parada já pedida.
  private Uni<Stop> answerUnlessInterrupted(TurnRequest request,
      OpenTurn open) {
    return Uni.createFrom().deferred(() -> open.interrupted
        ? Uni.createFrom().nothing()
        : answerEvents(request, open));
  }

  // WHY: a quebra é recuperada antes das ferramentas, para virar volta sem fim;
  // a falha de uma ferramenta ou de uma porta atravessa o laço.
  private Uni<Stop> answerEvents(TurnRequest request, OpenTurn open) {
    return inference.turn(request)
        .onFailure().recoverWithCompletion()
        .onItem()
        .transformToUniAndConcatenate(event -> handle(event, open))
        .toUni();
  }

  private Uni<Stop> handle(InferenceEvent event, OpenTurn open) {
    if (open.ended != null) {
      return carryOn();
    }
    return switch (event) {
      case TurnEnded ended -> {
        open.ended = ended;
        yield carryOn();
      }
      case ToolRequested(var call) -> answering.answer(call, open.exchanges);
    };
  }

  private Uni<LoopOutcome> close(int number, OpenTurn open) {
    TurnEnded ended = open.ended;
    if (ended == null) {
      lastStatus = TurnStatus.UNAVAILABLE;
      return report(new Stop(LoopEnd.PROVIDER, NO_REASON));
    }
    usage = usage.plus(ended.usage());
    lastStatus = ended.status();
    return gate.turnEnded(number, ended)
        .flatMap(settled -> proceed(ended, open));
  }

  private Uni<LoopOutcome> proceed(TurnEnded ended, OpenTurn open) {
    if (ended.status() != TurnStatus.COMPLETED) {
      retryAfter = ended.retryAfter();
      return report(new Stop(LoopEnd.PROVIDER, NO_REASON));
    }
    if (open.exchanges.isEmpty()) {
      return report(new Stop(LoopEnd.FINISHED, NO_REASON));
    }
    history.add(new PastTurn(open.exchanges, ended.continuation()));
    return nextTurn();
  }

  private Uni<LoopOutcome> report(Stop stop) {
    LoopReport report = new LoopReport(stop.end(), lastStatus,
        stop.gateReason(), turns, answering.reads(), answering.parts(), usage,
        answering.calls(),
        retryAfter);
    List<ToolExchange> exchanges = history.stream()
        .flatMap(turn -> turn.exchanges().stream()).toList();
    return Uni.createFrom().item(new LoopOutcome(report, exchanges));
  }

  static Stop denial(Admission admission) {
    return new Stop(LoopEnd.GATE, admission.reason());
  }

  static Uni<Stop> stop(Stop stop) {
    return Uni.createFrom().item(stop);
  }

  static Uni<Stop> carryOn() {
    return Uni.createFrom().nullItem();
  }

  record Stop(LoopEnd end, String gateReason) {
  }

  private static final class OpenTurn {

    private final List<ToolExchange> exchanges = new ArrayList<>();
    private TurnEnded ended;
    private boolean interrupted;
  }
}
