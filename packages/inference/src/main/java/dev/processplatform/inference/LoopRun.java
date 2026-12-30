package dev.processplatform.inference;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import dev.processplatform.inference.domain.model.Admission;
import dev.processplatform.inference.domain.model.CallRecord;
import dev.processplatform.inference.domain.model.InferenceEvent;
import dev.processplatform.inference.domain.model.InferenceEvent.ToolRequested;
import dev.processplatform.inference.domain.model.InferenceEvent.TurnEnded;
import dev.processplatform.inference.domain.model.InferenceUsage;
import dev.processplatform.inference.domain.model.LoopEnd;
import dev.processplatform.inference.domain.model.LoopLimits;
import dev.processplatform.inference.domain.model.LoopOutcome;
import dev.processplatform.inference.domain.model.LoopReport;
import dev.processplatform.inference.domain.model.PastTurn;
import dev.processplatform.inference.domain.model.ToolCall;
import dev.processplatform.inference.domain.model.ToolDefinition;
import dev.processplatform.inference.domain.model.ToolExchange;
import dev.processplatform.inference.domain.model.ToolKind;
import dev.processplatform.inference.domain.model.ToolResult;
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
 * informou. Todo outro desfecho não prova que nada foi gerado, e o teto continua
 * contado.
 */
final class LoopRun {

  private static final String UNKNOWN_TOOL = "unknown_tool";
  private static final String INVALID_ARGUMENTS = "invalid_arguments";
  private static final String CALL_LIMIT_REACHED = "call_limit_reached";
  private static final String TIMED_OUT = "timed_out";
  private static final String NO_REASON = "";

  private final TurnInference inference;
  private final Map<String, RegisteredTool> tools;
  private final TurnGate gate;
  private final LoopLimits limits;
  private final TurnRequest asked;
  private final List<PastTurn> history;
  private final List<CallRecord> calls = new ArrayList<>();
  private InferenceUsage usage = InferenceUsage.NONE;
  private TurnStatus lastStatus = TurnStatus.COMPLETED;
  private Duration retryAfter = Duration.ZERO;
  private int turns;
  private int reads;
  private int parts;
  private int refusalsInARow;

  LoopRun(TurnInference inference, Map<String, RegisteredTool> tools,
      TurnGate gate, LoopLimits limits, TurnRequest asked) {
    this.inference = inference;
    this.tools = tools;
    this.gate = gate;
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
        .flatMap(stop -> stop == null ? close(number, open) : report(stop));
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
      case ToolRequested requested -> answer(requested.call(), open);
    };
  }

  private Uni<Stop> answer(ToolCall call, OpenTurn open) {
    RegisteredTool registered = tools.get(call.name());
    if (registered == null) {
      reads++;
      return answered(open, call, CallRecord.UNKNOWN_TOOL,
          ToolResult.refused(UNKNOWN_TOOL));
    }
    ToolDefinition definition = registered.definition();
    boolean beyondLimit = countAndCheckLimit(definition.kind());
    if (definition.input().mismatch("", call.arguments()).isPresent()) {
      return answered(open, call, definition.name(),
          ToolResult.refused(INVALID_ARGUMENTS));
    }
    if (beyondLimit) {
      return beyondLimit(open, call, definition);
    }
    return gate.admitCall(call)
        .flatMap(admission -> admission.isAdmitted()
            ? run(open, call, registered)
            : denied(call, admission));
  }

  private boolean countAndCheckLimit(ToolKind kind) {
    if (kind == ToolKind.READ) {
      reads++;
      return reads > limits.reads();
    }
    parts++;
    return parts > limits.parts();
  }

  private Uni<Stop> beyondLimit(OpenTurn open, ToolCall call,
      ToolDefinition definition) {
    if (definition.kind() == ToolKind.READ) {
      return answered(open, call, definition.name(),
          ToolResult.refused(CALL_LIMIT_REACHED));
    }
    calls.add(new CallRecord(definition.name(), CALL_LIMIT_REACHED));
    return stop(new Stop(LoopEnd.PART_LIMIT, NO_REASON));
  }

  private Uni<Stop> denied(ToolCall call, Admission admission) {
    calls.add(new CallRecord(call.name(), admission.reason()));
    return stop(denial(admission));
  }

  // WHY: só a leitura tem prazo, porque recusar por demora uma gravação que
  // ainda pode acontecer faria o modelo pedir a mesma parte de novo.
  private Uni<Stop> run(OpenTurn open, ToolCall call,
      RegisteredTool registered) {
    ToolDefinition definition = registered.definition();
    Uni<ToolResult> result = registered.tool().call(call.arguments());
    if (definition.kind() == ToolKind.READ) {
      result = result.ifNoItem().after(limits.readTimeout())
          .recoverWithItem(() -> ToolResult.refused(TIMED_OUT));
    }
    return result
        .flatMap(found -> answered(open, call, definition.name(), found));
  }

  private Uni<Stop> answered(OpenTurn open, ToolCall call, String toolName,
      ToolResult result) {
    open.exchanges.add(new ToolExchange(call, result));
    calls.add(new CallRecord(toolName,
        result.refused() ? result.refusalCode() : CallRecord.ANSWERED));
    countRefusal(result);
    if (refusalsInARow >= limits.consecutiveRefusals()) {
      return stop(new Stop(LoopEnd.REPEATED_REFUSALS, NO_REASON));
    }
    return carryOn();
  }

  private void countRefusal(ToolResult result) {
    if (!result.refused()) {
      refusalsInARow = 0;
    } else if (!CALL_LIMIT_REACHED.equals(result.refusalCode())) {
      refusalsInARow++;
    }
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
    history.add(new PastTurn(open.exchanges));
    return nextTurn();
  }

  private Uni<LoopOutcome> report(Stop stop) {
    LoopReport report = new LoopReport(stop.end(), lastStatus,
        stop.gateReason(), turns, reads, parts, usage, calls, retryAfter);
    List<ToolExchange> exchanges = history.stream()
        .flatMap(turn -> turn.exchanges().stream()).toList();
    return Uni.createFrom().item(new LoopOutcome(report, exchanges));
  }

  private static Stop denial(Admission admission) {
    return new Stop(LoopEnd.GATE, admission.reason());
  }

  private static Uni<Stop> stop(Stop stop) {
    return Uni.createFrom().item(stop);
  }

  private static Uni<Stop> carryOn() {
    return Uni.createFrom().nullItem();
  }

  private record Stop(LoopEnd end, String gateReason) {
  }

  private static final class OpenTurn {

    private final List<ToolExchange> exchanges = new ArrayList<>();
    private TurnEnded ended;
    private boolean interrupted;
  }
}
