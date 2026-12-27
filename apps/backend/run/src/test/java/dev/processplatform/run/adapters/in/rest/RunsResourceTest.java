package dev.processplatform.run.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.anEmptyMap;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasEntry;
import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.RunKeyOwner;
import dev.processplatform.process.graph.domain.model.RunKeyValue;
import dev.processplatform.run.core.domain.model.ActivationId;
import dev.processplatform.run.core.domain.model.Actor;
import dev.processplatform.run.core.domain.model.ArmedBoundary;
import dev.processplatform.run.core.domain.model.Authorship;
import dev.processplatform.run.core.domain.model.BoundaryCycle;
import dev.processplatform.run.core.domain.model.BoundaryRef;
import dev.processplatform.run.core.domain.model.ChildStart;
import dev.processplatform.run.core.domain.model.Closing;
import dev.processplatform.run.core.domain.model.EngineState;
import dev.processplatform.run.core.domain.model.IdempotencyKey;
import dev.processplatform.run.core.domain.model.InterpreterEffect;
import dev.processplatform.run.core.domain.model.MessageListener;
import dev.processplatform.run.core.domain.model.MessageSubscription;
import dev.processplatform.run.core.domain.model.Outcome;
import dev.processplatform.run.core.domain.model.ParentRun;
import dev.processplatform.run.core.domain.model.ProcessRef;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.SignalListener;
import dev.processplatform.run.core.domain.model.SignalSubscription;
import dev.processplatform.run.core.domain.model.StartTaken;
import dev.processplatform.run.core.domain.model.StepStates;
import dev.processplatform.run.core.domain.model.TaskForm;
import dev.processplatform.run.core.domain.model.Termination;
import dev.processplatform.run.core.domain.model.TimelineEntry;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;

@QuarkusTest
@TestSecurity(user = "sub-ana")
@OidcSecurity(claims = {@Claim(key = "iss", value = "https://issuer.test/pool"),
    @Claim(key = "sub", value = "sub-ana")})
class RunsResourceTest extends ResourceTestBase {

  private static Authorship bySystem(String key) {
    return new Authorship(WORKSPACE, Actor.system(), new IdempotencyKey(key),
        STARTED);
  }

  private ProcessRun waitingForAna(ProcessRun run) {
    TaskForm form = new TaskForm(TaskForm.StepKind.TASK,
        TaskForm.Resolution.COMPLETE, List.of(), List.of(), List.of(),
        Map.of());
    ProcessRun opened = run.project(new InterpreterEffect.StepOpened(
        new ActivationId("token-1"), "n-buy", "Comprar", form,
        Optional.empty(), Optional.empty()),
        bySystem("evt-step")).state();
    ProcessRun waiting = opened.project(
        new InterpreterEffect.MilestoneReached(new ActivationId("milestone-1"),
            "n-buy", "Comprar", "approved"),
        bySystem("evt-step")).state();
    runs.put(WORKSPACE, waiting);
    return waiting;
  }

  @Test
  void answersAnEmptyPageWhenTheWorkspaceHasNoRuns() {
    given().when().get(RUNS).then().statusCode(200).body("items", empty())
        .body("nextCursor", nullValue());
  }

  @Test
  void listsTheRunsByLifecycleAndStart() {
    store("r-2", "c-1", 2);
    store("r-1", "c-2", 1);
    ProcessRun closed = store("r-3", "c-1", 3)
        .reconcile(new EngineState.Closed(Closing.Cause.COMPLETED,
            Optional.of(new Outcome(Outcome.Kind.COMPLETED, "Comprado")),
            Optional.empty()), bySystem("evt-end"))
        .state();
    runs.put(WORKSPACE, closed);

    given().when().get(RUNS).then().statusCode(200)
        .body("items.runId", contains("r-1", "r-2", "r-3"))
        .body("items[2].lifecycle", is("closed"))
        .body("items[2].closing.cause", is("completed"))
        .body("items[2].closing.outcome.label", is("Comprado"))
        .body("items[2].closing.termination", nullValue());
    given().queryParam("state", "active").when().get(RUNS).then()
        .statusCode(200).body("items.runId", contains("r-1", "r-2"));
    given().queryParam("state", "").queryParam("cursor", "").when().get(RUNS)
        .then().statusCode(200).body("items", hasSize(3));
  }

  @Test
  void showsWhichTerminationEndClosedTheRun() {
    ProcessRun terminated = store("r-1", "c-1", 0)
        .project(new InterpreterEffect.Finished(
            new Outcome(Outcome.Kind.REJECTED, "Recusado"),
            Optional.of(new Termination("n-stop", "Encerrar tudo"))),
            bySystem("evt-end"))
        .state();
    runs.put(WORKSPACE, terminated);

    given().when().get(RUNS + "/r-1").then().statusCode(200)
        .body("closing.cause", is("completed"))
        .body("closing.outcome.label", is("Recusado"))
        .body("closing.termination.step", is("n-stop"))
        .body("closing.termination.name", is("Encerrar tudo"));
  }

  private void startedAt(String run, StartTaken start) {
    ProcessRun begun = store(run, "c-1", 0)
        .project(new InterpreterEffect.RunStartTaken(start),
            bySystem("evt-start"))
        .state();
    runs.put(WORKSPACE, begun);
  }

  @Test
  void showsTheStartByWhichTheRunBegan() {
    startedAt("r-1", new StartTaken("n-order", "Pedido recebido",
        Optional.of("message"), Optional.of("pedido.recebido")));
    startedAt("r-2", new StartTaken("n-manual", "Compra avulsa",
        Optional.empty(), Optional.empty()));
    store("r-3", "c-1", 0);

    given().when().get(RUNS + "/r-1").then().statusCode(200)
        .body("start.step", is("n-order"))
        .body("start.stepName", is("Pedido recebido"))
        .body("start.kind", is("message"))
        .body("start.eventName", is("pedido.recebido"));
    given().when().get(RUNS + "/r-2").then().statusCode(200)
        .body("start.kind", is("none"))
        .body("start.eventName", nullValue());
    given().when().get(RUNS + "/r-3").then().statusCode(200)
        .body("start", nullValue());
  }

  @Test
  void pagesWithTheCursorOfThePreviousPage() {
    for (int index = 0; index < 22; index++) {
      store("r-" + (100 + index), "c-1", index);
    }

    String cursor = given().when().get(RUNS).then().statusCode(200)
        .body("items", hasSize(20)).body("nextCursor", notNullValue())
        .extract().path("nextCursor");

    given().queryParam("cursor", cursor).when().get(RUNS).then()
        .statusCode(200).body("items.runId", contains("r-120", "r-121"))
        .body("nextCursor", nullValue());
  }

  @Test
  void refusesAnUnknownLifecycle() {
    given().queryParam("state", "running").when().get(RUNS).then()
        .statusCode(400).body("error.code", is("invalid_input"));
  }

  @Test
  void showsTheRunWithItsStepsAndVersion() {
    waitingForAna(store("r-1", "c-1", 0));

    given().when().get(RUNS + "/r-1").then().statusCode(200)
        .body("runId", is("r-1")).body("cardId", is("c-1"))
        .body("boardId", is("b-1")).body("processId", is("p-buy"))
        .body("processVersion", is(2)).body("processName", is("Compras"))
        .body("bindingKey", is("k-buy")).body("bindingVersion", is(3))
        .body("milestones", contains("approved"))
        .body("trigger", is("column")).body("startedBy", is("p-bruno"))
        .body("startedAt", is("2026-12-10T12:00:00Z"))
        .body("lifecycle", is("active"))
        .body("activations[0].activationId", is("token-1"))
        .body("activations[0].taskId", is("r-1.token-1"))
        .body("activations[0].waiting", is("person"))
        .body("activations[0].stepName", is("Comprar"))
        .body("activations[0].dueAt", nullValue())
        .body("activations[0].eventName", nullValue())
        .body("activations[1].taskId", nullValue())
        .body("activations[1].waiting", is("milestone"))
        .body("activations[1].milestone", is("approved"))
        .body("pending", nullValue()).body("closing", nullValue());
  }

  /** A filha da execução "r-1", iniciada pela ativação dada. */
  private ProcessRun childOf(ProcessRun mother, String activation,
      long minutesAfter) {
    ActivationId origin = new ActivationId(activation);
    ProcessRun child = ProcessRun.startChild(
        new ChildStart(WORKSPACE, RunId.childOf(mother.id(), origin),
            new ParentRun(mother.id(), origin), new ProcessRef("p-pay", 3)),
        mother, Optional.of("Pagamento"),
        new Authorship(WORKSPACE, Actor.system(),
            new IdempotencyKey("rec-" + activation),
            STARTED.plusSeconds(minutesAfter * 60)))
        .state();
    runs.put(WORKSPACE, child);
    return child;
  }

  @Test
  void showsTheMotherOfAChildAndTheChildThatAStepWaitsFor() {
    ProcessRun mother = store("r-1", "c-1", 0);
    runs.put(WORKSPACE, mother.project(new InterpreterEffect.ChildStarted(
        new ActivationId("token-1"), "sp", "Pagar",
        new RunId("r-1.token-1"), new ProcessRef("p-pay", 3)),
        bySystem("evt-child")).state());
    childOf(mother, "token-1", 1);

    given().when().get(RUNS + "/r-1").then().statusCode(200)
        .body("parentRunId", nullValue())
        .body("parentActivationId", nullValue())
        .body("activations[0].waiting", is("child"))
        .body("activations[0].childRunId", is("r-1.token-1"))
        .body("activations[0].taskId", nullValue());
    given().when().get(RUNS + "/r-1.token-1").then().statusCode(200)
        .body("parentRunId", is("r-1"))
        .body("parentActivationId", is("token-1"))
        .body("processId", is("p-pay"))
        .body("milestones", empty());
  }

  @Test
  void listsTheChildrenOfARunFromTheOldest() {
    ProcessRun mother = store("r-1", "c-1", 0);
    childOf(mother, "token-2", 2);
    childOf(mother, "token-1", 1);
    store("r-2", "c-2", 3);

    given().when().get(RUNS + "/r-1/children").then().statusCode(200)
        .body("items.runId", contains("r-1.token-1", "r-1.token-2"))
        .body("items[0].parentRunId", is("r-1"))
        .body("nextCursor", nullValue());
    given().when().get(RUNS + "/r-9/children").then().statusCode(404)
        .body("error.code", is("not_found"));
  }

  @Test
  void showsTheTimerThatWaitsForTheClockWithItsDueDate() {
    runs.put(WORKSPACE, store("r-1", "c-1", 0).project(
        new InterpreterEffect.TimerStarted(new ActivationId("token-2"),
            "n-wait", "Esperar a entrega",
            Instant.parse("2026-12-11T12:00:00Z")),
        bySystem("evt-timer")).state());

    given().when().get(RUNS + "/r-1").then().statusCode(200)
        .body("activations[0].waiting", is("time"))
        .body("activations[0].taskId", nullValue())
        .body("activations[0].step", is("n-wait"))
        .body("activations[0].stepName", is("Esperar a entrega"))
        .body("activations[0].dueAt", is("2026-12-11T12:00:00Z"));
  }

  @Test
  void showsTheWaitForASignalWithItsEventAndDueDate() {
    runs.put(WORKSPACE, store("r-1", "c-1", 0).project(
        new InterpreterEffect.SignalWaitStarted(new ActivationId("token-2"),
            "n-wait", "Esperar pagamento", Optional.of("pagamento-confirmado"),
            Optional.of(Instant.parse("2026-12-11T12:00:00Z"))),
        bySystem("evt-wait")).state());

    given().when().get(RUNS + "/r-1").then().statusCode(200)
        .body("activations[0].activationId", is("token-2"))
        .body("activations[0].waiting", is("signal"))
        .body("activations[0].taskId", nullValue())
        .body("activations[0].eventName", is("pagamento-confirmado"))
        .body("activations[0].dueAt", is("2026-12-11T12:00:00Z"));
  }

  private ProcessRun listeningTo(ProcessRun run, SignalListener... listeners) {
    ProcessRun listening = run.project(
        new InterpreterEffect.SignalListeners(List.of(listeners)),
        bySystem("evt-listening")).state();
    runs.put(WORKSPACE, listening);
    return listening;
  }

  private static SignalListener boundary(SignalSubscription subscription,
      String stepName, String id, String name, boolean interrupting) {
    return new SignalListener(subscription, stepName,
        Optional.of(new TaskForm.ExceptionOption(id, name, interrupting)));
  }

  @Test
  void showsTheSignalThatTheWaitOfTheStepListensTo() {
    listeningTo(waitingForAna(store("r-1", "c-1", 0)),
        new SignalListener(
            new SignalSubscription("n-wait", "token-2", "parada.geral"),
            "Aguardar parada", Optional.empty()));

    given().when().get(RUNS + "/r-1").then().statusCode(200)
        .body("signalSubscriptions", hasSize(1))
        .body("signalSubscriptions[0].activationId", is("token-2"))
        .body("signalSubscriptions[0].step", is("n-wait"))
        .body("signalSubscriptions[0].stepName", is("Aguardar parada"))
        .body("signalSubscriptions[0].signalName", is("parada.geral"))
        .body("signalSubscriptions[0]", hasKey("exception"))
        .body("signalSubscriptions[0].exception", nullValue());
  }

  @Test
  void showsTheBoundariesThatListenAndWhetherTheyInterruptTheStep() {
    SignalSubscription named = new SignalSubscription("n-buy", "token-1",
        "parada.geral");
    SignalSubscription any = new SignalSubscription("n-buy", "token-1", null);
    listeningTo(waitingForAna(store("r-1", "c-1", 0)),
        boundary(named, "Comprar", "n-stop", "Parada", true),
        boundary(any, "Comprar", "n-notice", "Aviso", false));

    given().when().get(RUNS + "/r-1").then().statusCode(200)
        .body("signalSubscriptions.activationId",
            contains("token-1", "token-1"))
        .body("signalSubscriptions[0].signalName", is("parada.geral"))
        .body("signalSubscriptions[0].exception.id", is("n-stop"))
        .body("signalSubscriptions[0].exception.name", is("Parada"))
        .body("signalSubscriptions[0].exception.interrupting", is(true))
        .body("signalSubscriptions[1]", hasKey("signalName"))
        .body("signalSubscriptions[1].signalName", nullValue())
        .body("signalSubscriptions[1].exception.id", is("n-notice"))
        .body("signalSubscriptions[1].exception.interrupting", is(false));
  }

  @Test
  void showsTheListeningOfTheSubprocessThatIsNotAnActivation() {
    listeningTo(waitingForAna(store("r-1", "c-1", 0)),
        boundary(new SignalSubscription("n-sub", "token-9", "parada.geral"),
            "Conferir", "n-stop", "Parada", true));

    given().when().get(RUNS).then().statusCode(200)
        .body("items[0].activations.activationId",
            contains("token-1", "milestone-1"))
        .body("items[0].signalSubscriptions.activationId",
            contains("token-9"))
        .body("items[0].signalSubscriptions.step", contains("n-sub"));
  }

  @Test
  void theRunThatListensToNoSignalAnswersAnEmptyList() {
    waitingForAna(store("r-1", "c-1", 0));

    given().when().get(RUNS + "/r-1").then().statusCode(200)
        .body("$", hasKey("signalSubscriptions"))
        .body("signalSubscriptions", empty());
  }

  private static ArmedBoundary armed(String step, Optional<String> activation,
      BoundaryRef boundary, Optional<Instant> dueAt) {
    return new ArmedBoundary(step, activation.map(ActivationId::new), boundary,
        dueAt.isPresent(), dueAt);
  }

  @Test
  void showsTheArmedBoundariesInTheActivationAndTheOnesOfTheBlock() {
    ProcessRun run = waitingForAna(store("r-1", "c-1", 0));
    runs.put(WORKSPACE,
        run.project(new InterpreterEffect.BoundariesArmed(List.of(
            armed("n-buy", Optional.of("token-1"),
                new BoundaryRef("n-late", "Prazo esgotado", "timer"),
                Optional.of(Instant.parse("2026-12-11T12:00:00Z"))),
            armed("n-buy", Optional.of("token-1"),
                new BoundaryRef("n-fail", "Falhou", "error"),
                Optional.empty()),
            armed("n-sub", Optional.empty(),
                new BoundaryRef("n-stop", "Parada", "signal"),
                Optional.empty()))),
            bySystem("evt-armed")).state());

    given().when().get(RUNS + "/r-1").then().statusCode(200)
        .body("activations[0].boundaries", hasSize(2))
        .body("activations[0].boundaries[0].step", is("n-buy"))
        .body("activations[0].boundaries[0].id", is("n-late"))
        .body("activations[0].boundaries[0].name", is("Prazo esgotado"))
        .body("activations[0].boundaries[0].trigger", is("timer"))
        .body("activations[0].boundaries[0].interrupting", is(true))
        .body("activations[0].boundaries[0].dueAt", is("2026-12-11T12:00:00Z"))
        .body("activations[0].boundaries[1].id", is("n-fail"))
        .body("activations[0].boundaries[1].interrupting", is(false))
        .body("activations[0].boundaries[1]", hasKey("dueAt"))
        .body("activations[0].boundaries[1].dueAt", nullValue())
        .body("activations[1].boundaries", empty())
        .body("blockBoundaries", hasSize(1))
        .body("blockBoundaries[0].step", is("n-sub"))
        .body("blockBoundaries[0].id", is("n-stop"));
  }

  private static ArmedBoundary repeating(String id, String cycle) {
    Instant start = Instant.parse("2026-12-11T12:00:00Z");
    return new ArmedBoundary("n-buy", Optional.of(new ActivationId("token-1")),
        new BoundaryRef(id, "Lembrete", "timer"), false,
        Optional.of(start.plusSeconds(7_200)),
        Optional.of(new BoundaryCycle(cycle, 2, start)));
  }

  @Test
  void showsTheOccurrenceThatTheBoundaryWaitsForAndHowManyThereAre() {
    ProcessRun run = waitingForAna(store("r-1", "c-1", 0));
    runs.put(WORKSPACE,
        run.project(new InterpreterEffect.BoundariesArmed(List.of(
            repeating("n-five", "R5/PT1H"), repeating("n-ever", "R/PT1H"),
            armed("n-buy", Optional.of("token-1"),
                new BoundaryRef("n-late", "Prazo esgotado", "timer"),
                Optional.of(Instant.parse("2026-12-11T15:00:00Z"))))),
            bySystem("evt-armed")).state());

    given().when().get(RUNS + "/r-1").then().statusCode(200)
        .body("activations[0].boundaries[0].occurrence", is(2))
        .body("activations[0].boundaries[0].occurrences", is(5))
        .body("activations[0].boundaries[0].dueAt",
            is("2026-12-11T14:00:00Z"))
        .body("activations[0].boundaries[1].occurrence", is(2))
        .body("activations[0].boundaries[1].occurrences", nullValue())
        .body("activations[0].boundaries[2]", hasKey("occurrence"))
        .body("activations[0].boundaries[2].occurrence", nullValue())
        .body("activations[0].boundaries[2].occurrences", nullValue());
  }

  @Test
  void theRunWithoutBoundariesAnswersEmptyLists() {
    waitingForAna(store("r-1", "c-1", 0));

    given().when().get(RUNS + "/r-1").then().statusCode(200)
        .body("activations[0].boundaries", empty())
        .body("$", hasKey("blockBoundaries"))
        .body("blockBoundaries", empty());
  }

  @Test
  void showsTheStepThatWaitsForAMessageAndItsDueDate() {
    runs.put(WORKSPACE, store("r-1", "c-1", 0).project(
        new InterpreterEffect.MessageWaitStarted(new ActivationId("token-2"),
            "n-wait", "Esperar pagamento", List.of("pagamento"),
            Optional.of(Instant.parse("2026-12-11T12:00:00Z"))),
        bySystem("evt-wait")).state());

    given().when().get(RUNS + "/r-1").then().statusCode(200)
        .body("activations[0].waiting", is("message"))
        .body("activations[0].taskId", nullValue())
        .body("activations[0].dueAt", is("2026-12-11T12:00:00Z"));
  }

  @Test
  void showsTheMessagesThatTheStepAndItsBoundaryAwait() {
    MessageListener step = new MessageListener(
        new MessageSubscription("n-wait", "token-2", "pagamento"),
        "Esperar pagamento", Optional.empty());
    MessageListener boundary = new MessageListener(
        new MessageSubscription("n-buy", "token-1", "cancelamento"),
        "Comprar", Optional.of(
            new TaskForm.ExceptionOption("n-stop", "Cancelado", true)));
    runs.put(WORKSPACE, waitingForAna(store("r-1", "c-1", 0)).project(
        new InterpreterEffect.MessageListeners(List.of(step, boundary)),
        bySystem("evt-listening")).state());

    given().when().get(RUNS + "/r-1").then().statusCode(200)
        .body("messageSubscriptions.activationId",
            contains("token-2", "token-1"))
        .body("messageSubscriptions[0].step", is("n-wait"))
        .body("messageSubscriptions[0].stepName", is("Esperar pagamento"))
        .body("messageSubscriptions[0].messageName", is("pagamento"))
        .body("messageSubscriptions[0]", hasKey("exception"))
        .body("messageSubscriptions[0].exception", nullValue())
        .body("messageSubscriptions[1].exception.id", is("n-stop"))
        .body("messageSubscriptions[1].exception.name", is("Cancelado"))
        .body("messageSubscriptions[1].exception.interrupting", is(true));
  }

  @Test
  void showsTheCorrelationKeysOfTheRunAndTheOneWithoutAValue() {
    RunKeyValue order = new RunKeyValue(RunKeyOwner.RUN, "key-pedido",
        Map.of("prop-numero", 7), List.of());
    RunKeyValue shop = new RunKeyValue(RunKeyOwner.RUN, "key-loja", Map.of(),
        List.of("Código da loja"));
    runs.put(WORKSPACE, waitingForAna(store("r-1", "c-1", 0)).project(
        new InterpreterEffect.CorrelationKeys(List.of(order, shop)),
        bySystem("evt-keys")).state());

    given().when().get(RUNS + "/r-1").then().statusCode(200)
        .body("correlationKeys.key", contains("key-pedido", "key-loja"))
        .body("correlationKeys[0].values", hasEntry("prop-numero", 7))
        .body("correlationKeys[0].missing", empty())
        .body("correlationKeys[1].missing", contains("Código da loja"));
  }

  /** A chave calculada pelos dados aparece antes de o dado existir. */
  @Test
  void showsTheKeyComputedFromTheDataBeforeAndAfterTheDataExist() {
    ProcessRun started = waitingForAna(store("r-1", "c-1", 0))
        .project(new InterpreterEffect.CorrelationKeys(
            List.of(new RunKeyValue(RunKeyOwner.RUN, "key-pedido", Map.of(),
                List.of("Número do pedido")))),
            bySystem("evt-start"))
        .state();
    runs.put(WORKSPACE, started);
    given().when().get(RUNS + "/r-1").then().statusCode(200)
        .body("correlationKeys.key", contains("key-pedido"))
        .body("correlationKeys[0].values", anEmptyMap())
        .body("correlationKeys[0].missing", contains("Número do pedido"));

    runs.put(WORKSPACE, started.project(
        new InterpreterEffect.CorrelationKeys(
            List.of(new RunKeyValue(RunKeyOwner.RUN, "key-pedido",
                Map.of("prop-numero", 7), List.of()))),
        bySystem("evt-data")).state());

    given().when().get(RUNS + "/r-1").then().statusCode(200)
        .body("correlationKeys[0].values", hasEntry("prop-numero", 7))
        .body("correlationKeys[0].missing", empty());
  }

  @Test
  void theRunThatAwaitsNoMessageAnswersAnEmptyList() {
    waitingForAna(store("r-1", "c-1", 0));

    given().when().get(RUNS + "/r-1").then().statusCode(200)
        .body("$", hasKey("messageSubscriptions"))
        .body("messageSubscriptions", empty())
        .body("correlationKeys", empty());
  }

  @Test
  void showsTheItemOfTheTaskOfAForEach() {
    TaskForm form = new TaskForm(TaskForm.StepKind.FOR_EACH,
        TaskForm.Resolution.COMPLETE, List.of(), List.of(), List.of(),
        Map.of(), Optional.of(new TaskForm.Item(1, "Gráfica Sul")));
    runs.put(WORKSPACE, store("r-1", "c-1", 0).project(
        new InterpreterEffect.StepOpened(new ActivationId("token-4"),
            "n-quote", "Cotar", form, Optional.empty(), Optional.empty()),
        bySystem("evt-item")).state());

    given().when().get(RUNS + "/r-1").then().statusCode(200)
        .body("activations[0].item.index", is(1))
        .body("activations[0].item.value", is("Gráfica Sul"));
  }

  @Test
  void showsTheCompensationTaskWithTheStepItUndoes() {
    TaskForm form = new TaskForm(TaskForm.StepKind.COMPENSATION,
        TaskForm.Resolution.COMPLETE, List.of(), List.of(), List.of(),
        Map.of(), Optional.empty(), Optional.of("Estornar o pagamento"));
    runs.put(WORKSPACE, store("r-1", "c-1", 0).project(
        new InterpreterEffect.CompensationStarted(
            new ActivationId("compensation-1"), "n-pay", "Pagar", form,
            Optional.empty()),
        bySystem("r-1/compensating")).state());

    given().when().get(RUNS + "/r-1").then().statusCode(200)
        .body("lifecycle", is("cancelling"))
        .body("activations[0].waiting", is("person"))
        .body("activations[0].taskId", is("r-1.compensation-1"))
        .body("activations[0].step", is("n-pay"))
        .body("activations[0].stepName", is("Desfazer: Pagar"))
        .body("activations[0].compensationOf", is("n-pay"))
        .body("activations[0].adHoc", is(false));
  }

  @Test
  void showsTheStateOfEachStepForTheDiagram() {
    Map<String, StepStates.State> states = new LinkedHashMap<>();
    states.put("n-start", StepStates.State.DONE);
    states.put("n-buy", StepStates.State.ACTIVE);
    states.put("sub/n-join", StepStates.State.WAITING);
    runs.put(WORKSPACE, waitingForAna(store("r-1", "c-1", 0))
        .markSteps(new StepStates(states, List.of("n-start:out"), Map.of(),
            Map.of("n-loop", new StepStates.Progress(2, 3)))));

    given().when().get(RUNS + "/r-1").then().statusCode(200)
        .body("stepStates.states.'n-start'", is("done"))
        .body("stepStates.states.'n-buy'", is("active"))
        .body("stepStates.states.'sub/n-join'", is("waiting"))
        .body("stepStates.takenExits", contains("n-start:out"))
        .body("stepStates.progress.'n-loop'.done", is(2))
        .body("stepStates.progress.'n-loop'.total", is(3));
  }

  @Test
  void showsTheRowsOfAGroupThatAStepLeft() {
    StepStates.StepData partners = new StepStates.StepData(
        Map.of("socios",
            List.of(Map.of("nome", "Ana", "assina", true),
                Map.of("nome", "Beto", "assina", false))),
        Optional.empty(), Optional.empty(), Map.of());
    runs.put(WORKSPACE, waitingForAna(store("r-1", "c-1", 0)).markSteps(
        new StepStates(Map.of("n-order", StepStates.State.DONE), List.of(),
            Map.of("n-order", partners))));

    given().when().get(RUNS + "/r-1").then().statusCode(200)
        .body("data.'n-order'.values.socios.nome", contains("Ana", "Beto"))
        .body("data.'n-order'.values.socios.assina", contains(true, false));
  }

  @Test
  void showsTheObjectAndTheListAnEventBrought() {
    StepStates.StepData payment = new StepStates.StepData(
        Map.of("pagamento.cliente",
            Map.of("nome", "Ana", "endereco", Map.of("cidade", "Recife")),
            "pagamento.itens", List.of(Map.of("sku", "a"))),
        Optional.empty(), Optional.empty(), Map.of());
    runs.put(WORKSPACE, waitingForAna(store("r-1", "c-1", 0)).markSteps(
        new StepStates(Map.of("payment", StepStates.State.DONE), List.of(),
            Map.of("payment", payment))));

    String values = "data.payment.values.";
    given().when().get(RUNS + "/r-1").then().statusCode(200)
        .body(values + "'pagamento.cliente'.nome", is("Ana"))
        .body(values + "'pagamento.cliente'.endereco.cidade", is("Recife"))
        .body(values + "'pagamento.itens'.sku", contains("a"));
  }

  @Test
  void showsTheDataEachStepLeftForTheNextOnes() {
    Map<String, StepStates.StepData> data = new LinkedHashMap<>();
    data.put("n-order", new StepStates.StepData(
        Map.of("valor", 500.0, "urgente", true), Optional.of("Baixo"),
        Optional.of("Sem pressa"), Map.of()));
    data.put("sub", new StepStates.StepData(Map.of(), Optional.empty(),
        Optional.empty(), Map.of("pedido", "P-1")));
    runs.put(WORKSPACE, waitingForAna(store("r-1", "c-1", 0)).markSteps(
        new StepStates(Map.of("n-order", StepStates.State.DONE), List.of(),
            data)));

    given().when().get(RUNS + "/r-1").then().statusCode(200)
        .body("data.'n-order'.values.valor", is(500.0f))
        .body("data.'n-order'.values.urgente", is(true))
        .body("data.'n-order'.exit", is("Baixo"))
        .body("data.'n-order'.note", is("Sem pressa"))
        .body("data.sub.exit", nullValue())
        .body("data.sub.inputs.pedido", is("P-1"));
  }

  @Test
  void leavesTheStateOfEachStepOutBeforeTheWorkflowSendsIt() {
    waitingForAna(store("r-1", "c-1", 0));

    given().when().get(RUNS + "/r-1").then().statusCode(200)
        .body("stepStates", nullValue()).body("data", nullValue());
  }

  @Test
  void aRunStillStartingIsNotFound() {
    given().when().get(RUNS + "/r-9").then().statusCode(404)
        .body("error.code", is("not_found"));
  }

  @Test
  void listsTheTimelineFromTheNewest() {
    store("r-1", "c-1", 0);
    RunId run = new RunId("r-1");
    timeline.append(WORKSPACE, run, new TimelineEntry("e-1", "run.started.v1",
        "p-bruno", STARTED, "corr-1", "evt-r-1", "{\"runId\":\"r-1\"}"));
    timeline.append(WORKSPACE, run, new TimelineEntry("e-2", "run.paused.v1",
        "p-ana", STARTED.plusSeconds(60), "corr-2", "k-pause",
        "{\"runId\":\"r-1\"}"));

    given().when().get(RUNS + "/r-1/timeline").then().statusCode(200)
        .body("items.eventId", contains("e-2", "e-1"))
        .body("items[0].type", is("run.paused.v1"))
        .body("items[0].actor", is("p-ana"))
        .body("items[0].occurredAt", is("2026-12-10T12:01:00Z"))
        .body("items[0].correlationId", is("corr-2"))
        .body("items[0].causationId", is("k-pause"))
        .body("items[0].body.runId", is("r-1"))
        .body("nextCursor", nullValue());
  }

  @Test
  void theTimelineOfARunStillStartingIsNotFound() {
    given().when().get(RUNS + "/r-9/timeline").then().statusCode(404);
  }

  @Test
  void listsTheRunsOfACard() {
    store("r-1", "c-1", 0);
    store("r-2", "c-2", 1);
    store("r-3", "c-1", 2);

    given().when().get("/v1/workspaces/w-1/cards/c-1/runs").then()
        .statusCode(200).body("items.runId", contains("r-1", "r-3"))
        .body("nextCursor", nullValue());
  }

  @Test
  void readingNeedsTheReadPermission() {
    store("r-1", "c-1", 0);
    grant(List.of("executions:manage"));

    given().when().get(RUNS).then().statusCode(403)
        .body("error.code", is("forbidden"));
    given().when().get(RUNS + "/r-1").then().statusCode(403);
    given().when().get(RUNS + "/r-1/timeline").then().statusCode(403);
    given().when().get("/v1/workspaces/w-1/cards/c-1/runs").then()
        .statusCode(403);
  }

  @Test
  void showsTheFieldsThatPassedWithoutCheckOnlyInTheirStep() {
    Map<String, StepStates.StepData> data = new LinkedHashMap<>();
    data.put("n-order", new StepStates.StepData(Map.of("documento", "1"),
        Optional.empty(), Optional.empty(), Map.of(), List.of("documento")));
    data.put("sub", new StepStates.StepData(Map.of(), Optional.empty(),
        Optional.empty(), Map.of()));
    runs.put(WORKSPACE, waitingForAna(store("r-1", "c-1", 0)).markSteps(
        new StepStates(Map.of("n-order", StepStates.State.DONE), List.of(),
            data)));

    given().when().get(RUNS + "/r-1").then().statusCode(200)
        .body("data.'n-order'.uncheckedFields", contains("documento"))
        .body("data.sub.uncheckedFields", nullValue());
  }
}
