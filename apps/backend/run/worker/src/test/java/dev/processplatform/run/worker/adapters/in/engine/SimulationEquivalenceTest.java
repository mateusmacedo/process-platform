package dev.processplatform.run.worker.adapters.in.engine;

import static dev.processplatform.process.graph.domain.model.BoundaryGraphs.after;
import static dev.processplatform.process.graph.domain.model.BoundaryGraphs.at;
import static dev.processplatform.process.graph.domain.model.EscalationGraphs.nonInterrupting;
import static dev.processplatform.process.graph.domain.model.EventGatewayGraphs.order;
import static dev.processplatform.process.graph.domain.model.EventGatewayGraphs.racing;
import static dev.processplatform.process.graph.domain.model.EventGatewayGraphs.stop;
import static dev.processplatform.process.graph.domain.model.FlowEventGraphs.chain;
import static dev.processplatform.process.graph.domain.model.FlowEventGraphs.cycling;
import static dev.processplatform.process.graph.domain.model.FlowEventGraphs.dated;
import static dev.processplatform.process.graph.domain.model.FlowEventGraphs.everyEvent;
import static dev.processplatform.process.graph.domain.model.FlowEventGraphs.lasting;
import static dev.processplatform.process.graph.domain.model.FlowEventGraphs.terminating;
import static dev.processplatform.process.graph.domain.model.RepetitionGraphs.PARALLEL;
import static dev.processplatform.process.graph.domain.model.RepetitionGraphs.repeated;
import static dev.processplatform.process.graph.domain.model.RepetitionGraphs.times;
import static dev.processplatform.process.graph.domain.model.RepetitionGraphs.until;
import static dev.processplatform.process.graph.domain.model.RunGraphs.automatic;
import static dev.processplatform.process.graph.domain.model.RunGraphs.branch;
import static dev.processplatform.process.graph.domain.model.RunGraphs.gateway;
import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.RunGraphs.withFields;
import static dev.processplatform.process.graph.domain.model.TestGraphs.around;
import static dev.processplatform.process.graph.domain.model.TestGraphs.end;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.time.Duration;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.cel.CelExpressionEngine;
import dev.processplatform.process.core.domain.model.Simulation;
import dev.processplatform.process.core.domain.model.SimulationResult;
import dev.processplatform.process.graph.domain.model.ActivityField;
import dev.processplatform.process.graph.domain.model.BoundaryGraphs;
import dev.processplatform.process.graph.domain.model.CalledProcess;
import dev.processplatform.process.graph.domain.model.DataMapping;
import dev.processplatform.process.graph.domain.model.Edge;
import dev.processplatform.process.graph.domain.model.ErrorGraphs;
import dev.processplatform.process.graph.domain.model.EscalationGraphs;
import dev.processplatform.process.graph.domain.model.EventDefinition;
import dev.processplatform.process.graph.domain.model.EventGatewayGraphs;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.MessageGraphs;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.Ports;
import dev.processplatform.process.graph.domain.model.PublishedGraphs;
import dev.processplatform.process.graph.domain.model.RunEvent;
import dev.processplatform.process.graph.domain.model.RunGraphs;
import dev.processplatform.process.graph.domain.model.RunOpenStep;
import dev.processplatform.process.graph.domain.model.ScriptGraphs;
import dev.processplatform.process.graph.domain.model.Semantics;
import dev.processplatform.process.graph.domain.model.SignalGraphs;
import dev.processplatform.process.graph.domain.model.StartGraphs;
import dev.processplatform.process.graph.domain.model.StartPoint;
import dev.processplatform.process.graph.domain.model.StepField;
import dev.processplatform.process.graph.domain.model.VersionRef;
import dev.processplatform.run.core.domain.model.AddressedMessage;
import dev.processplatform.run.core.domain.model.SignalBroadcast;

/**
 * Equivalência entre a simulação do {@code process-core} e o workflow no
 * {@code TestWorkflowEnvironment} (ADR 0039): as mesmas respostas, no mesmo
 * desenho, levam ao mesmo estado, ao mesmo desfecho, aos mesmos dados e às
 * mesmas etapas abertas, com o mesmo formulário, e ao mesmo andamento dos
 * Laços. Os cenários cobrem todos os tipos de nó, a decisão que a regra toma
 * e a que cai para uma pessoa (ADR 0019), os Laços (ADR 0041), as bordas que o
 * relógio, o erro, a escalação, a mensagem e o sinal acionam, com os mesmos
 * relógios armados, o tempo numa etapa do fluxo, o Fim de término (ADR 0043), o
 * Início por evento, o gateway baseado em eventos e os dados da chamada.
 *
 * <p>
 * NOTE: com a variável {@code RECORD_HISTORIES} apontando para uma pasta, o
 * teste grava ali o histórico de cada cenário, que o
 * {@link RecordedHistoriesReplayTest} reproduz.
 */
class SimulationEquivalenceTest {

  private static final Simulation SIMULATION = new Simulation(
      new CelExpressionEngine());
  private static final String CALLED = "p-sub";
  private static final String INNER = "p-sub-inner";
  private static final String RUN = "r-eq";
  private static final String EXPIRE = "expire";
  private static final String RECEIVE = "receive";
  private static final String BROADCAST = "broadcast";
  private static final Duration BETWEEN_CLOCKS = Duration.ofHours(1);
  private static final String AN_HOUR = "PT1H";
  private static final String TWO_HOURS = "PT2H";
  private static final String TIME = "prazo";
  private static final String PAST = "2020-01-01T00:00:00Z";
  private static final String AFTER = "after";
  private static final String EACH = "fe";

  /**
   * O que chega a uma etapa, pelo endereço dela: a resposta de uma pessoa, a
   * mensagem ou o sinal que a borda dela captura, pelo nome, ou o vencimento de
   * uma borda, uma hora depois do que veio antes.
   */
  private record Answer(String step, String action, List<String> exits,
      Map<String, Object> values, String exception) {

    static Answer expire(String step, String boundary) {
      return new Answer(step, EXPIRE, List.of(), Map.of(), boundary);
    }

    static Answer receive(String step, String message,
        Map<String, Object> values) {
      return new Answer(step, RECEIVE, List.of(), values, message);
    }

    static Answer broadcast(String step, String signal,
        Map<String, Object> values) {
      return new Answer(step, BROADCAST, List.of(), values, signal);
    }

    static Answer complete(String step) {
      return complete(step, Map.of());
    }

    static Answer complete(String step, Map<String, Object> values) {
      return new Answer(step, DecisionInput.COMPLETE, List.of(), values,
          null);
    }

    static Answer choose(String step, String... exits) {
      return new Answer(step, DecisionInput.CHOOSE, List.of(exits), Map.of(),
          null);
    }

    static Answer raise(String step, String exception) {
      return new Answer(step, DecisionInput.RAISE, List.of(), Map.of(),
          exception);
    }

    RunEvent event() {
      return switch (action) {
        case DecisionInput.CHOOSE -> new RunEvent.Choose(step, null, exits,
            values, null);
        case DecisionInput.RAISE -> new RunEvent.Raise(step, null, exception,
            null);
        case EXPIRE -> new RunEvent.DeadlineReached(step, null, exception);
        case RECEIVE -> new RunEvent.MessageReceived(step, null, exception,
            values);
        case BROADCAST -> new RunEvent.SignalReceived(step, null, exception,
            values);
        default -> new RunEvent.Complete(step, null, values, null);
      };
    }

    DecisionInput decision(String eventId, String activation) {
      return new DecisionInput(eventId, RUN + "." + activation, activation,
          step, action, exits, values, null, exception);
    }
  }

  @Test
  void theScenariosCoverEveryNodeKind() {
    Set<NodeKind> covered = EnumSet.noneOf(NodeKind.class);
    for (Graph drawing : List.of(personSteps(), gateways(),
        exceptionAndSubprocesses(), loops(), forEach(), passingThrow(),
        receivingOrder(), calculating(), racingEvents())) {
      covered.addAll(kindsIn(drawing));
    }

    assertEquals(EnumSet.allOf(NodeKind.class), covered);
  }

  @Test
  void theStepsThatAPersonResolvesOfEveryKind() {
    assertEquivalent("person-steps", personSteps(), PublishedGraphs.none(),
        List.of(Answer.complete("pedido", Map.of("valor", 1500.0)),
            Answer.complete("h"), Answer.complete("auto"),
            Answer.complete("msg"), Answer.complete("tm"),
            Answer.choose("we", Ports.RECEIVED),
            Answer.choose("ok", Ports.APPROVED)));
  }

  @Test
  void theGatewaysTheJoinsAndTheDecisionThatFallsToAPerson() {
    assertEquivalent("gateways", gateways(), PublishedGraphs.none(),
        List.of(Answer.complete("pedido", Map.of("valor", 1500.0)),
            Answer.complete("revisao"), Answer.complete("ta"),
            Answer.complete("tb"),
            Answer.choose("is", "x", "y"), Answer.complete("tx"),
            Answer.complete("ty"), Answer.choose("d2", "p")));
  }

  @Test
  void theExceptionAndTheEmbeddedAndCalledSubprocesses() {
    Graph calledInner = around(task("ct"));

    assertEquivalent("exception-subprocess", exceptionAndSubprocesses(),
        PublishedGraphs.of(Map.of(new VersionRef(CALLED, 1), calledInner)),
        List.of(Answer.raise("h", "x"), Answer.complete("sp/it"),
            Answer.complete("sc/ct")));
  }

  /**
   * O Laço interno chega ao limite e sai por ele e recomeça na volta do
   * externo; a execução para com os dois Laços contando (ADR 0041).
   */
  @Test
  void theLoopsThatReachTheLimitAndStartOver() {
    assertEquivalent("loops", loops(), PublishedGraphs.none(),
        List.of(Answer.complete("a"), Answer.complete("b"),
            Answer.choose("db", "again"), Answer.complete("b"),
            Answer.choose("db", "again"), Answer.choose("da", "again"),
            Answer.complete("a"), Answer.complete("b")));
  }

  /**
   * O "para cada" abre dois itens de três, abre o terceiro quando o primeiro
   * termina e deixa o resultado alinhado, com {@code null} no item sem valor
   * (ADR 0041).
   */
  @Test
  void theItemsOfAForEachUpToTheLimit() {
    assertEquivalent("for-each", forEach(), PublishedGraphs.none(),
        List.of(Answer.complete("pedido",
            Map.of("itens", List.of("a", "b", "c"))),
            Answer.complete("fe", Map.of("nota", 10.0)),
            Answer.complete("fe"),
            Answer.complete("fe", Map.of("nota", 30.0))));
  }

  @Test
  void theThrowEventWithoutDefinitionIsPassedThrough() {
    assertEquivalent("throw-event", passingThrow(), PublishedGraphs.none(),
        List.of(Answer.complete("a"), Answer.complete("b")));
  }

  @Test
  void theScriptThatConcludesByItself() {
    assertEquivalent("script-step", calculating(), PublishedGraphs.none(),
        List.of(Answer.complete("a"), Answer.complete("b")));
  }

  /** NOTE: a mensagem declarada só existe a partir da quarta semântica. */
  @Test
  void theReceiveTaskThatTheMessageResolves() {
    Map<String, Object> cargo = Map.of("numero", 7, "cliente", "Ana");
    Answer review = Answer.complete("conferir");
    SimulationResult simulated = SIMULATION.run(receivingOrder(), Map.of(),
        List.of(new RunEvent.MessageReceived("r", null, MessageGraphs.ORDER,
            cargo), review.event()),
        PublishedGraphs.none(), Semantics.CURRENT);

    try (WorkflowRig rig = WorkflowRig.of(receivingOrder(),
        Semantics.CURRENT)) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      rig.activities().nextProjection();
      workflow.message(new AddressedMessage("m-1", "evt-m", "token-1",
          MessageGraphs.ORDER, cargo));
      Map<String, EffectView.StepOpened> open = new LinkedHashMap<>();
      track(open, rig.activities().nextProjection());
      workflow.decide(review.decision("e-1",
          oldestOpen(open, "conferir").activation()));
      RunView view = rig.stub(RUN).getResult(RunView.class);

      assertEquals(2, simulated.applied());
      assertSameEnd(simulated, view);
    }
  }

  /** O fim da execução, igual nos dois lados: o desfecho e os dados. */
  private static void assertSameEnd(SimulationResult simulated, RunView view) {
    assertEquals(statusOf(simulated), view.status());
    assertEquals(simulated.outcome().kind(), view.outcomeKind());
    assertEquals(simulated.outcome().label(), view.outcomeLabel());
    assertEquals(dataOf(simulated), view.data());
  }

  @Test
  void theProcessWithEachEventOfTheFlow() {
    Answer approve = Answer.complete("aprovar");
    SimulationResult simulated = SIMULATION.run(everyEvent(), Map.of(),
        List.of(new RunEvent.MessageReceived("wm", null,
            MessageGraphs.CANCELLED, Map.of()),
            Answer.expire("wt", null).event(), approve.event()),
        PublishedGraphs.none(), Semantics.CURRENT);

    try (WorkflowRig rig = WorkflowRig.of(everyEvent(), Semantics.CURRENT)) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      EffectView.MessageWaitStarted wait = Projected.effectOf(
          EffectView.MessageWaitStarted.class,
          rig.activities().nextProjection());
      workflow.message(new AddressedMessage("m-1", "evt-m", wait.activation(),
          MessageGraphs.CANCELLED, Map.of()));
      rig.activities().nextProjection();
      rig.environment().sleep(BETWEEN_CLOCKS);
      Map<String, EffectView.StepOpened> open = new LinkedHashMap<>();
      track(open, rig.activities().nextProjection());
      workflow.decide(approve.decision("e-1",
          oldestOpen(open, "aprovar").activation()));
      RunView view = rig.stub(RUN).getResult(RunView.class);

      assertEquals(3, simulated.applied());
      assertSameEnd(simulated, view);
    }
  }

  /** A tarefa que recebe o pedido, guarda a carga e leva à conferência. */
  private static Graph receivingOrder() {
    return MessageGraphs.sequence(
        MessageGraphs.receiving("r", "pedido", "origem"), task("conferir"));
  }

  /** O pedido, a parada geral ou o prazo de uma hora, o que vier primeiro. */
  private static Graph racingEvents() {
    return racing(order("m"), stop("p"), EventGatewayGraphs.clock("t"));
  }

  @Test
  void theTimeOrTheSignalThatDecidesTheEventGateway() {
    assertEquivalentToday(racingEvents(), Answer.expire("t", null),
        Answer.complete("t-t"));
    assertEquivalentToday(racingEvents(),
        Answer.broadcast("p", SignalGraphs.STOP, Map.of("motivo", "chuva")),
        Answer.complete("t-p"));
  }

  @Test
  void theMessageThatDecidesTheEventGateway() {
    Map<String, Object> cargo = Map.of("numero", 7, "cliente", "Ana");
    Answer next = Answer.complete("t-m");
    SimulationResult simulated = SIMULATION.run(racingEvents(), Map.of(),
        List.of(new RunEvent.MessageReceived("m", null, MessageGraphs.ORDER,
            cargo), next.event()),
        PublishedGraphs.none(), Semantics.CURRENT);

    try (WorkflowRig rig = WorkflowRig.of(racingEvents(),
        Semantics.CURRENT)) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      EffectView.MessageWaitStarted wait = Projected.effectOf(
          EffectView.MessageWaitStarted.class,
          rig.activities().nextProjection());
      workflow.message(new AddressedMessage("m-1", "evt-m", wait.activation(),
          MessageGraphs.ORDER, cargo));
      EffectView.StepOpened opened = Projected.openedAt("t-m",
          rig.activities().nextProjection());
      workflow.decide(next.decision("e-1", opened.activation()));
      RunView view = rig.stub(RUN).getResult(RunView.class);

      assertEquals(2, simulated.applied());
      assertSameEnd(simulated, view);
    }
  }

  @Test
  void theEventsThatStartTheProcess() {
    assertEquivalentStart(
        SignalGraphs.capturing(StartGraphs.byMessage("i", "pedido"),
            "pedido"),
        StartGraphs.by("i", Map.of("numero", 7.0, "cliente", "Ana")));
    assertEquivalentStart(
        SignalGraphs.capturing(StartGraphs.bySignal("i", "parada"), "aviso"),
        StartGraphs.by("i", Map.of("motivo", "chuva")));
    assertEquivalentStart(StartGraphs.byCycle("i", "R/PT1H"),
        StartGraphs.by("i", Map.of()));
    assertEquivalentStart(StartGraphs.plain("i"), StartGraphs.at("i"));
  }

  /** O Início dado, ao lado de outro sem gatilho, até o fim da execução. */
  private static void assertEquivalentStart(Node start, StartPoint point) {
    Graph drawing = StartGraphs.alternatives(start, StartGraphs.plain("s"));
    Answer next = Answer.complete("t-i");
    SimulationResult simulated = SIMULATION.run(drawing, point, Map.of(),
        List.of(next.event()), PublishedGraphs.none(), Semantics.CURRENT,
        null);

    try (WorkflowRig rig = WorkflowRig.of(drawing, Semantics.CURRENT)) {
      RunWorkflow workflow = rig.start(WorkflowRig.input(RUN, List.of())
          .startingAt(StartInput.of(point)));
      EffectView.StepOpened opened = Projected.openedAt("t-i",
          rig.activities().nextProjection());
      workflow.decide(next.decision("e-1", opened.activation()));
      RunView view = rig.stub(RUN).getResult(RunView.class);

      assertEquals(1, simulated.applied());
      assertSameEnd(simulated, view);
    }
  }

  /**
   * A chamada manda o valor do pedido, e a versão chamada decide por ele e
   * devolve o que foi pago. NOTE: a simulação anda dentro da versão chamada, e o
   * workflow a executa numa filha; a mãe termina igual nos dois.
   */
  @Test
  void theDataThatGoesIntoTheCallAndComesBack() {
    Map<String, Object> amount = Map.of("valor", 1500.0);
    Map<String, Object> paid = Map.of("pago", 1400.0);
    SimulationResult simulated = SIMULATION.run(callingWithTheAmount(),
        Map.of(),
        List.of(Answer.complete("pedido", amount).event(),
            Answer.complete("sc/alto", paid).event()),
        PublishedGraphs.of(Map.of(new VersionRef(CALLED, 1), paying())),
        Semantics.CURRENT);

    try (WorkflowRig rig = WorkflowRig.of(callingWithTheAmount(),
        Semantics.CURRENT)) {
      rig.activities().version(CALLED, 1,
          new VersionDocuments(WorkflowRig.document(paying()), List.of(),
              Semantics.CURRENT.number()));
      RunWorkflow workflow = rig.start(RUN, List.of());
      EffectView.StepOpened order = Projected.openedAt("pedido",
          rig.activities().nextProjectionOf(RUN));
      workflow.decide(Answer.complete("pedido", amount).decision("e-1",
          order.activation()));
      String child = Projected.effectOf(EffectView.ChildStarted.class,
          rig.activities().nextProjectionOf(RUN)).childRunId();
      EffectView.StepOpened high = Projected.openedAt("alto",
          rig.activities().nextProjectionOf(child));
      rig.current(child).decide(new DecisionInput("e-2",
          child + "." + high.activation(), high.activation(), "alto",
          DecisionInput.COMPLETE, List.of(), paid, null, null));
      RunView view = rig.stub(RUN).getResult(RunView.class);

      assertEquals(2, simulated.applied());
      assertEquals(statusOf(simulated), view.status());
      assertEquals(Map.of("total", 1400.0), view.data().get("sc"));
      assertEquals(dataOf(simulated).get("sc"), view.data().get("sc"));
    }
  }

  /** O pedido, com o valor, e a chamada que o manda e lê o total pago. */
  private static Graph callingWithTheAmount() {
    Node order = withFields(task("pedido"),
        RunGraphs.field("valor", "number").withKey("valor"));
    Node calling = node("sc", NodeKind.SUBPROCESS)
        .with(NodeField.CALLED, new CalledProcess(CALLED, "Sub", 1))
        .with(NodeField.DATA_INPUTS,
            List.of(
                new DataMapping("i1", "valor", "etapas.pedido.valor")))
        .with(NodeField.DATA_OUTPUTS,
            List.of(new DataMapping("o1", "total", "etapas.alto.pago")));
    return chain(order, calling);
  }

  /** A versão chamada decide o caminho pelo valor que recebeu. */
  private static Graph paying() {
    Node decision = automatic(gateway("d", NodeKind.DECISION,
        branch("acima", "entrada.valor > 1000"),
        branch("abaixo", "entrada.valor <= 1000")));
    Node high = withFields(task("alto"),
        RunGraphs.field("pago", "number").withKey("pago"));
    return graph(
        List.of(node("s", NodeKind.START), decision, high, task("baixo"),
            end("e")),
        List.of(link("s", "d"), link("d", "acima", "alto"),
            link("d", "abaixo", "baixo"), link("alto", "e"),
            link("baixo", "e")));
  }

  /** A tarefa antes e a depois do evento de lançamento sem definição. */
  private static Graph passingThrow() {
    return graph(
        List.of(node("s", NodeKind.START), task("a"),
            node("x", NodeKind.THROW_EVENT), task("b"), end("e")),
        List.of(link("s", "a"), link("a", "x"), link("x", "b"),
            link("b", "e")));
  }

  @Test
  void theApprovalThatRepeatsUntilTwoOfThreeApprove() {
    assertEquivalent("approval-repetition", twoOfThree(),
        PublishedGraphs.none(), Semantics.CURRENT,
        List.of(Answer.choose("dir", Ports.APPROVED),
            Answer.choose("dir", Ports.APPROVED), Answer.complete("comprar")));
  }

  /**
   * Três diretores, dos quais dois bastam, e a decisão que lê a lista das
   * respostas, com a posição vazia de quem foi dispensado.
   */
  private static Graph twoOfThree() {
    String approvals = "size(etapas.dir.saida.filter(s, s == 'Aprovado'))";
    Node directors = repeated(node("dir", NodeKind.APPROVAL),
        until(times(PARALLEL, "3"), approvals + " >= 2"));
    Node outcome = automatic(gateway("d", NodeKind.DECISION,
        branch("sim", approvals + " >= 2"),
        branch("nao", approvals + " < 2")));
    return graph(
        List.of(node("s", NodeKind.START), directors, outcome,
            task("comprar"), end("e"), end("recusado")),
        List.of(link("s", "dir"), link("dir", "d"),
            link("d", "sim", "comprar"), link("d", "nao", "recusado"),
            link("comprar", "e")));
  }

  /** O script entre duas tarefas. */
  private static Graph calculating() {
    return graph(
        List.of(node("s", NodeKind.START), task("a"),
            ScriptGraphs.script("x", ScriptGraphs.result("total",
                ActivityField.Type.NUMBER)),
            task("b"), end("e")),
        List.of(link("s", "a"), link("a", "x"), link("x", "b"),
            link("b", "e")));
  }

  @Test
  void theSubprocessCalledByACalledSubprocess() {
    Graph innermost = around(task("ct"));
    Graph called = callingIn("sc2", INNER, "Sub2");

    assertEquivalent("called-by-called", callingIn("sc", CALLED, "Sub"),
        PublishedGraphs.of(Map.of(new VersionRef(CALLED, 1), called,
            new VersionRef(INNER, 1), innermost)),
        List.of(Answer.complete("sc/sc2/ct")));
  }

  /** O Início, o subprocesso que chama a versão 1 do processo e o Fim. */
  private static Graph callingIn(String id, String process, String name) {
    Node calling = node(id, NodeKind.SUBPROCESS).with(NodeField.CALLED,
        new CalledProcess(process, name, 1));
    return graph(List.of(node("s", NodeKind.START), calling, end("e")),
        List.of(link("s", id), link(id, "e")));
  }

  /** A tarefa "a" com um aviso em uma hora e o prazo em duas. */
  @Test
  void theClocksOfTheBoundariesOfATask() {
    assertEquivalentBoundaries(
        ErrorGraphs.guarded(task("a"),
            nonInterrupting(after("aviso", "a", AN_HOUR)),
            after(TIME, "a", TWO_HOURS)),
        Answer.expire("a", "aviso"), Answer.expire("a", TIME),
        Answer.complete("r-aviso"), Answer.complete("r-prazo"));
  }

  @Test
  void theTaskThatEndsBeforeTheClockOfItsBoundary() {
    assertEquivalentBoundaries(
        ErrorGraphs.guarded(task("a"), after(TIME, "a", AN_HOUR)),
        Answer.complete("a"), Answer.complete("after"));
  }

  @Test
  void theClockOfTheBoundaryOfASubprocess() {
    assertEquivalentBoundaries(
        ErrorGraphs.guarded(RunGraphs.subprocess("sp", around(task("it"))),
            after(TIME, "sp", AN_HOUR)),
        Answer.expire("sp", TIME), Answer.complete("r-prazo"));
  }

  /**
   * NOTE: a simulação só vence o relógio quando o roteiro pede, e o workflow
   * vence sozinho o que já passou; o estado depois do disparo é o mesmo.
   */
  @Test
  void theDateOfTheBoundaryThatHasAlreadyPassed() {
    assertEquivalentBoundaries(
        ErrorGraphs.guarded(task("a"), at(TIME, "a", PAST)),
        Answer.expire("a", TIME), Answer.complete("r-prazo"));
  }

  @Test
  void theBoundaryWithTheTimeoutOfTheEarlierDrawings() {
    assertEquivalentBoundaries(
        ErrorGraphs.guarded(task("a"),
            RunGraphs.timeout(TIME, "a", RunGraphs.hours(1))),
        Answer.expire("a", TIME), Answer.complete("r-prazo"));
  }

  /**
   * O relógio passa do item que terminou para o seguinte sem recomeçar, e a
   * pessoa que aciona a exceção retira os itens abertos.
   */
  @Test
  void theBoundariesOfAForEach() {
    Map<String, Object> items = Map.of("itens", List.of("a", "b", "c"));

    assertEquivalentBoundaries(
        guardedForEach(nonInterrupting(after("aviso", EACH, AN_HOUR)),
            after(TIME, EACH, TWO_HOURS), RunGraphs.exception("x", EACH)),
        Answer.complete("pedido", items), Answer.complete(EACH),
        Answer.expire(EACH, "aviso"), Answer.complete(EACH),
        Answer.raise(EACH, "x"), Answer.complete("r-aviso"),
        Answer.complete("r-x"));
  }

  @Test
  void theDataThatTellsTheTimeOfTheBoundary() {
    assertEquivalentBoundaries(timedByTheOrder(),
        Answer.complete("pedido", Map.of(TIME, AN_HOUR)),
        Answer.expire("a", TIME), Answer.complete("r-prazo"));
  }

  @Test
  void theDataThatDoesNotTellTheTimeOfTheBoundary() {
    assertEquivalentBoundaries(timedByTheOrder(), Answer.complete("pedido"),
        Answer.complete("a"), Answer.complete("after"));
  }

  @Test
  void theErrorAndTheEscalationThatTheBoundariesCatch() {
    assertEquivalentBoundaries(
        ErrorGraphs.guarded(ErrorGraphs.failingSubprocess(),
            ErrorGraphs.catching("b", "sp", "estoque")),
        Answer.complete("sp/t1"), Answer.complete("r-b"));
    assertEquivalentBoundaries(
        EscalationGraphs.guarded(
            EscalationGraphs.escalatingSubprocess("atraso"), nonInterrupting(
                EscalationGraphs.catching("b", "sp", "atraso"))),
        Answer.complete("sp/t1"), Answer.complete("r-b"),
        Answer.complete("sp/t3"), Answer.complete("after"));
  }

  @Test
  void theMessageAndTheSignalThatTheBoundariesCatch() {
    assertEquivalentBoundaries(
        MessageGraphs.guarded(task("a"),
            nonInterrupting(MessageGraphs.catching("n", "a", "pedido")),
            MessageGraphs.catching("b", "a", "cancelado")),
        Answer.receive("a", MessageGraphs.ORDER,
            Map.of("numero", 7, "cliente", "Ana")),
        Answer.receive("a", MessageGraphs.CANCELLED, Map.of()),
        Answer.complete("r-n"), Answer.complete("r-b"));
    assertEquivalentBoundaries(
        SignalGraphs.guarded(task("a"),
            SignalGraphs.catching("b", "a", "parada")),
        Answer.broadcast("a", SignalGraphs.STOP, Map.of("motivo", "chuva")),
        Answer.complete("r-b"));
  }

  @Test
  void theTimesOfTheStepsOfTheFlow() {
    assertEquivalentToday(
        chain(lasting("wt", NodeKind.TIMER, AN_HOUR),
            lasting("we", NodeKind.WAIT_EVENT, "PT30M"),
            cycling("wc", NodeKind.TIMER, "R3/PT1H"), task(AFTER)),
        Answer.expire("wt", null), Answer.expire("we", null),
        Answer.expire("wc", null), Answer.complete(AFTER));
  }

  /** NOTE: o workflow vence sozinho a data que já passou. */
  @Test
  void theDateOfTheStepThatHasAlreadyPassed() {
    assertEquivalentToday(
        chain(dated("wd", NodeKind.WAIT_EVENT, PAST), task(AFTER)),
        Answer.expire("wd", null), Answer.complete(AFTER));
  }

  @Test
  void theDataThatTellsTheTimeOfTheStep() {
    assertEquivalentToday(waitingAsOrdered(),
        Answer.complete("pedido", Map.of(TIME, AN_HOUR)),
        Answer.expire("wt", null), Answer.complete(AFTER));
  }

  @Test
  void theStepWhoseTimeIsNotCalculatedGoesToAPerson() {
    assertEquivalentToday(waitingAsOrdered(), Answer.complete("pedido"),
        Answer.complete("wt"), Answer.complete(AFTER));
  }

  /** O pedido que diz o tempo da etapa "wt" e a tarefa "after". */
  private static Graph waitingAsOrdered() {
    return chain(
        withFields(task("pedido"),
            RunGraphs.field(TIME, "text").withKey(TIME)),
        lasting("wt", NodeKind.TIMER, "etapas.pedido.prazo"), task(AFTER));
  }

  /**
   * NOTE: a atividade em curso que o término cancela fica fora, porque a
   * simulação não executa atividade; quem a prova é o
   * {@link InterpreterWorkflowTerminateTest}.
   */
  @Test
  void theTerminateEndOfTheRun() {
    assertEquivalentToday(cancellingTheOrder(),
        Answer.complete("pedido", Map.of("itens", List.of("a", "b", "c"))),
        Answer.complete("aprovar"));
  }

  @Test
  void theTerminateEndOfASubprocess() {
    assertEquivalentToday(ErrorGraphs.guarded(endingInside(terminating("x"))),
        Answer.complete("sp/t"), Answer.complete(AFTER));
  }

  @Test
  void theErrorOfATerminateEndThatTheBoundaryCatches() {
    Node both = BoundaryGraphs.defining(end("x"),
        EventDefinition.ErrorDefinition.of("erro", "estoque"),
        EventDefinition.TerminateDefinition.of("tudo"));

    assertEquivalentToday(
        ErrorGraphs.guarded(endingInside(both),
            ErrorGraphs.catching("b", "sp", "estoque")),
        Answer.complete("sp/t"), Answer.complete("r-b"));
  }

  /** O subprocesso "sp", em que "t" leva ao Fim dado ao lado de "outra". */
  private static Node endingInside(Node ending) {
    return RunGraphs.subprocess("sp", SignalGraphs
        .parallel(List.of(task("t"), ending), List.of(task("outra"))));
  }

  /**
   * O pedido, com a lista, e três caminhos: uma tarefa, o "para cada" de dois
   * itens por vez e a aprovação que leva ao Fim de término.
   */
  private static Graph cancellingTheOrder() {
    Node order = withFields(task("pedido"),
        RunGraphs.list("itens", "text").withKey("itens"));
    Node each = node(EACH, NodeKind.FOR_EACH)
        .with(NodeField.SOURCE, "etapas.pedido.itens")
        .with(NodeField.MAX_CONCURRENCY, 2.0);
    return graph(
        List.of(node("s", NodeKind.START), order,
            RunGraphs.split("p", "a", "b", "c"), task("conferir"), each,
            task("aprovar"), end("e1"), end("e2"), terminating("x")),
        List.of(link("s", "pedido"), link("pedido", "p"),
            link("p", "a", "conferir"), link("p", "b", EACH),
            link("p", "c", "aprovar"), link("conferir", "e1"),
            link(EACH, "e2"), link("aprovar", "x")));
  }

  /** O pedido que diz o tempo da borda da tarefa "a". */
  private static Graph timedByTheOrder() {
    return afterTheOrder(RunGraphs.field(TIME, "text").withKey(TIME),
        task("a"), after(TIME, "a", "etapas.pedido.prazo"));
  }

  /** O "para cada" de dois itens por vez da lista que o pedido traz. */
  private static Graph guardedForEach(Node... boundaries) {
    Node each = node(EACH, NodeKind.FOR_EACH)
        .with(NodeField.SOURCE, "etapas.pedido.itens")
        .with(NodeField.MAX_CONCURRENCY, 2.0);
    return afterTheOrder(RunGraphs.list("itens", "text").withKey("itens"),
        each, boundaries);
  }

  /**
   * O pedido com um campo, a etapa guardada pelas bordas e a tarefa "after";
   * cada borda leva à tarefa "r-" mais o id dela.
   */
  private static Graph afterTheOrder(StepField field, Node guarded,
      Node... boundaries) {
    List<Node> nodes = new ArrayList<>(List.of(node("s", NodeKind.START),
        withFields(task("pedido"), field), guarded, task("after"),
        end("e")));
    List<Edge> edges = new ArrayList<>(List.of(link("s", "pedido"),
        link("pedido", guarded.id()), link(guarded.id(), "after"),
        link("after", "e")));
    for (Node boundary : boundaries) {
      String handler = "r-" + boundary.id();
      nodes.add(boundary);
      nodes.add(task(handler));
      edges.add(link(boundary.id(), handler));
      edges.add(link(handler, "e"));
    }
    return graph(nodes, edges);
  }

  /** Início, as etapas que uma pessoa resolve, o Fim e uma anotação. */
  private static Graph personSteps() {
    Node order = withFields(task("pedido"),
        RunGraphs.required("valor", "number"));
    return graph(
        List.of(node("s", NodeKind.START), order,
            node("h", NodeKind.HUMAN_TASK), node("auto",
                NodeKind.AUTOMATED_TASK),
            node("msg", NodeKind.SEND_MESSAGE), node("tm", NodeKind.TIMER),
            node("we", NodeKind.WAIT_EVENT), node("ok", NodeKind.APPROVAL),
            end("e"),
            node("fim-recusa", NodeKind.END).with(NodeField.OUTCOME,
                "rejected"),
            node("nota", NodeKind.ANNOTATION),
            node("dado", NodeKind.DATA_OBJECT)),
        List.of(link("pedido", "dado"), link("dado", "h"),
            link("s", "pedido"), link("pedido", "h"), link("h", "auto"),
            link("auto", "msg"), link("msg", "tm"), link("tm", "we"),
            link("we", Ports.RECEIVED, "ok"),
            link("ok", Ports.APPROVED, "e"),
            link("ok", Ports.REJECTED, "fim-recusa")));

  }

  /**
   * A decisão pela regra, as aberturas e junções, a decisão inclusiva da
   * pessoa e a decisão que a regra não consegue tomar (ADR 0019).
   */
  private static Graph gateways() {
    Node order = withFields(task("pedido"),
        RunGraphs.required("valor", "number").withKey("valor"));
    Node byRule = automatic(gateway("d1", NodeKind.DECISION,
        branch("alto", "etapas.pedido.valor > 1000"),
        branch("baixo", "etapas.pedido.valor <= 1000")));
    Node undecided = automatic(gateway("d2", NodeKind.DECISION,
        branch("p", "etapas.pedido.inexistente > 1"),
        branch("q", "etapas.pedido.inexistente < 1")));
    Node inclusive = gateway("is", NodeKind.INCLUSIVE_SPLIT,
        branch("x", null), branch("y", null));
    return graph(
        List.of(node("s", NodeKind.START), order, task("revisao"), byRule,
            RunGraphs.split("ps", "a", "b"), task("ta"), task("tb"),
            node("pj", NodeKind.PARALLEL_JOIN), inclusive, task("tx"),
            task("ty"), node("ij", NodeKind.INCLUSIVE_JOIN), undecided,
            node("m", NodeKind.MERGE), end("e")),
        List.of(link("s", "pedido"), link("pedido", "revisao"),
            link("revisao", "d1"), link("d1", "alto", "ps"),
            link("d1", "baixo", "m"),
            link("ps", "a", "ta"), link("ps", "b", "tb"), link("ta", "pj"),
            link("tb", "pj"), link("pj", "is"), link("is", "x", "tx"),
            link("is", "y", "ty"), link("tx", "ij"), link("ty", "ij"),
            link("ij", "d2"), link("d2", "p", "m"), link("d2", "q", "m"),
            link("m", "e")));

  }

  /**
   * Um Laço dentro do ciclo de outro: o interno repete a etapa b, o externo
   * repete desde a etapa a, e cada limite atingido segue o próprio caminho.
   */
  private static Graph loops() {
    return graph(
        List.of(node("s", NodeKind.START), RunGraphs.loop("o", 2), task("a"),
            RunGraphs.loop("i", 2), task("b"), again("db"), again("da"),
            end("e"), node("x", NodeKind.END).with(NodeField.OUTCOME,
                "rejected")),
        List.of(link("s", "o"), link("o", Ports.NEXT, "a"), link("a", "i"),
            link("i", Ports.NEXT, "b"), link("b", "db"),
            link("db", "again", "i"), link("db", "done", "da"),
            link("i", Ports.EXHAUSTED, "da"), link("da", "again", "o"),
            link("da", "done", "e"), link("o", Ports.EXHAUSTED, "x")));
  }

  /** O pedido com a lista, o "para cada" sobre ela e a conferência. */
  private static Graph forEach() {
    Node order = withFields(task("pedido"),
        RunGraphs.list("itens", "text").withKey("itens"));
    Node each = withFields(node("fe", NodeKind.FOR_EACH)
        .with(NodeField.SOURCE, "etapas.pedido.itens")
        .with(NodeField.MAX_CONCURRENCY, 2.0),
        RunGraphs.field("nota", "number").withKey("nota"));
    return graph(
        List.of(node("s", NodeKind.START), order, each, task("conferir"),
            end("e")),
        List.of(link("s", "pedido"), link("pedido", "fe"),
            link("fe", "conferir"), link("conferir", "e")));
  }

  private static Node again(String id) {
    return gateway(id, NodeKind.DECISION, branch("again", null),
        branch("done", null));
  }

  /** A exceção acionada numa etapa e os subprocessos embutido e chamado. */
  private static Graph exceptionAndSubprocesses() {
    Graph inner = around(task("it"));
    Node calling = node("sc", NodeKind.SUBPROCESS).with(NodeField.CALLED,
        new CalledProcess(CALLED, "Sub", 1));
    return graph(
        List.of(node("s", NodeKind.START), node("h", NodeKind.HUMAN_TASK),
            RunGraphs.exception("x", "h"), RunGraphs.subprocess("sp", inner),
            calling, end("e"), end("e-normal")),
        List.of(link("s", "h"), link("h", "e-normal"), link("x", "sp"),
            link("sp", "sc"), link("sc", "e")));

  }

  private static void assertEquivalent(String scenario, Graph drawing,
      PublishedGraphs published, List<Answer> answers) {
    assertEquivalent(scenario, drawing, published, Semantics.FIRST, answers);
  }

  private static void assertEquivalent(String scenario, Graph drawing,
      PublishedGraphs published, Semantics semantics, List<Answer> answers) {
    SimulationResult simulated = simulated(drawing, published, answers,
        semantics);
    try (WorkflowRig rig = new WorkflowRig(
        documentsOf(drawing, published, semantics))) {
      assertEquivalent(rig, simulated, answers);
      rig.recordHistory(RUN, scenario);
    }
  }

  /** NOTE: os gatilhos da borda só valem a partir da quinta semântica. */
  private static void assertEquivalentBoundaries(Graph drawing,
      Answer... answers) {
    assertEquivalentToday(drawing, answers);
  }

  /** Na semântica de hoje, que tem os eventos do fluxo e o Fim de término. */
  private static void assertEquivalentToday(Graph drawing,
      Answer... answers) {
    List<Answer> script = List.of(answers);
    SimulationResult simulated = simulated(drawing, PublishedGraphs.none(),
        script, Semantics.CURRENT);
    try (WorkflowRig rig = WorkflowRig.of(drawing, Semantics.CURRENT)) {
      assertEquivalent(rig, simulated, script);
    }
  }

  private static SimulationResult simulated(Graph drawing,
      PublishedGraphs published, List<Answer> answers, Semantics semantics) {
    List<RunEvent> events = new ArrayList<>();
    for (Answer answer : answers) {
      events.add(answer.event());
    }
    SimulationResult simulated = SIMULATION.run(drawing, Map.of(), events,
        published, semantics);
    assertEquals(answers.size(), simulated.applied(),
        "a simulação recusou uma resposta: " + simulated.issues());
    return simulated;
  }

  private static void assertEquivalent(WorkflowRig rig,
      SimulationResult simulated, List<Answer> answers) {
    RunWorkflow workflow = rig.start(RUN, List.of());
    Map<String, EffectView.StepOpened> open = new LinkedHashMap<>();
    Projection last = rig.activities().nextProjection();
    track(open, last);
    List<String> clocks = clocksAfter(last, List.of());
    int sequence = 0;
    for (Answer answer : answers) {
      send(answer, rig, workflow, open, ++sequence);
      last = rig.activities().nextProjection();
      track(open, last);
      clocks = clocksAfter(last, clocks);
    }
    RunView view = simulated.status() == SimulationResult.Status.COMPLETED
        ? rig.stub(RUN).getResult(RunView.class)
        : workflow.view();

    assertEquals(statusOf(simulated), view.status());
    assertEquals(simulated.outcome() == null
        ? null
        : simulated.outcome().kind(), view.outcomeKind());
    assertEquals(simulated.outcome() == null
        ? null
        : simulated.outcome().label(), view.outcomeLabel());
    assertEquals(dataOf(simulated), view.data());
    assertEquals(formsOf(simulated), formsOf(open));
    assertEquals(clocksOf(simulated), clocks);
    assertEquals(progressOf(simulated), last.steps().progress());
  }

  /** Leva a resposta ao workflow; o vencimento chega com o tempo passando. */
  private static void send(Answer answer, WorkflowRig rig,
      RunWorkflow workflow, Map<String, EffectView.StepOpened> open,
      int sequence) {
    switch (answer.action()) {
      case EXPIRE -> rig.environment().sleep(BETWEEN_CLOCKS);
      case BROADCAST -> workflow.signalBroadcast(new SignalBroadcast(
          "d-" + sequence, answer.exception(), answer.values()));
      case RECEIVE -> workflow.message(new AddressedMessage("m-" + sequence,
          "evt-" + sequence, activationOf(answer, open), answer.exception(),
          answer.values()));
      default -> workflow.decide(answer.decision("e-" + sequence,
          activationOf(answer, open)));
    }
  }

  private static String activationOf(Answer answer,
      Map<String, EffectView.StepOpened> open) {
    EffectView.StepOpened step = oldestOpen(open, answer.step());
    assertNotNull(step, "o workflow não abriu " + answer.step());
    return step.activation();
  }

  /**
   * As etapas abertas pela ativação, na ordem em que abriram: o "para cada"
   * deixa várias abertas na mesma etapa, uma por item. A etapa sai pela
   * decisão ou retirada pela borda.
   */
  private static void track(Map<String, EffectView.StepOpened> open,
      Projection projection) {
    for (EffectView effect : projection.effects()) {
      if (effect instanceof EffectView.StepOpened opened) {
        open.put(opened.activation(), opened);
      } else if (effect instanceof EffectView.DecisionTaken taken
          && taken.activation() != null) {
        open.remove(taken.activation());
      } else if (effect instanceof EffectView.StepWithdrawn withdrawn) {
        open.remove(withdrawn.activation());
      }
    }
  }

  /** Os relógios das bordas armados depois da projeção, como etapa e borda. */
  private static List<String> clocksAfter(Projection projection,
      List<String> before) {
    List<EffectView.BoundariesArmed> armed = Projected
        .effectsOf(EffectView.BoundariesArmed.class, projection);
    return armed.isEmpty()
        ? before
        : armed.getLast().boundaries().stream()
            .filter(boundary -> boundary.dueAt() != null)
            .map(boundary -> clock(boundary.step(), boundary.exception()))
            .sorted().toList();
  }

  private static List<String> clocksOf(SimulationResult simulated) {
    List<String> clocks = new ArrayList<>();
    for (RunOpenStep step : simulated.open()) {
      for (RunOpenStep.BoundaryTimer timer : step.boundaryTimers()) {
        clocks.add(clock(step.step(), timer.exception()));
      }
    }
    return clocks.stream().sorted().toList();
  }

  private static String clock(String step, String boundary) {
    return step + ":" + boundary;
  }

  /**
   * A etapa aberta há mais tempo no endereço, como a simulação escolhe a
   * ficha quando a resposta não diz qual.
   */
  private static EffectView.StepOpened oldestOpen(
      Map<String, EffectView.StepOpened> open, String step) {
    for (EffectView.StepOpened opened : open.values()) {
      if (opened.step().equals(step)) {
        return opened;
      }
    }
    return null;
  }

  private static VersionDocuments documentsOf(Graph drawing,
      PublishedGraphs published, Semantics semantics) {
    List<VersionDocuments.CalledVersion> called = new ArrayList<>();
    for (String process : List.of(CALLED, INNER)) {
      published.find(new VersionRef(process, 1))
          .ifPresent(graph -> called.add(new VersionDocuments.CalledVersion(
              process, 1, WorkflowRig.document(graph))));
    }
    return new VersionDocuments(WorkflowRig.document(drawing), called,
        semantics.number());
  }

  private static String statusOf(SimulationResult simulated) {
    return simulated.status() == SimulationResult.Status.COMPLETED
        ? RunView.COMPLETED
        : RunView.RUNNING;
  }

  private static Map<String, StepStatesView.ProgressView> progressOf(
      SimulationResult simulated) {
    Map<String, StepStatesView.ProgressView> progress = new LinkedHashMap<>();
    simulated.progress().forEach((step, counted) -> progress.put(step,
        new StepStatesView.ProgressView(counted.done(), counted.total())));
    return progress;
  }

  private static Map<String, Map<String, Object>> dataOf(
      SimulationResult simulated) {
    Map<String, Map<String, Object>> data = new LinkedHashMap<>();
    simulated.data().forEach((key, step) -> data.put(key, step.values()));
    return data;
  }

  private static Map<String, EffectView.FormView> formsOf(
      SimulationResult simulated) {
    Map<String, EffectView.FormView> forms = new LinkedHashMap<>();
    for (RunOpenStep step : simulated.open()) {
      if (step.resolution() != null) {
        forms.put(step.step(), EffectViews.opened(step, null, null).form());
      }
    }
    return forms;
  }

  private static Map<String, EffectView.FormView> formsOf(
      Map<String, EffectView.StepOpened> open) {
    Map<String, EffectView.FormView> forms = new LinkedHashMap<>();
    for (EffectView.StepOpened opened : open.values()) {
      forms.put(opened.step(), opened.form());
    }
    return forms;
  }

  private static Set<NodeKind> kindsIn(Graph drawing) {
    Set<NodeKind> kinds = EnumSet.noneOf(NodeKind.class);
    for (Node node : drawing.nodes()) {
      kinds.add(node.kind());
      Graph inner = node.data().process();
      if (inner != null) {
        kinds.addAll(kindsIn(inner));
      }
    }
    return kinds;
  }
}
