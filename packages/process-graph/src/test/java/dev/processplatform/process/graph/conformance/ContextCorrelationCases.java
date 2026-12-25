package dev.processplatform.process.graph.conformance;

import static dev.processplatform.process.graph.domain.model.CorrelationGraphs.ORDER_KEY;
import static dev.processplatform.process.graph.domain.model.CorrelationGraphs.PAID;
import static dev.processplatform.process.graph.domain.model.CorrelationGraphs.STORE_KEY;
import static dev.processplatform.process.graph.domain.model.CorrelationGraphs.payment;
import static dev.processplatform.process.graph.domain.model.CorrelationGraphs.received;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.catching;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.receiving;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.waiting;
import static dev.processplatform.process.graph.domain.model.RunDriver.complete;
import static dev.processplatform.process.graph.domain.model.RunGraphs.subprocess;
import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.SubscriptionGraphs.ASKING;
import static dev.processplatform.process.graph.domain.model.SubscriptionGraphs.KEY_ID;
import static dev.processplatform.process.graph.domain.model.SubscriptionGraphs.NUMBER_PATH;
import static dev.processplatform.process.graph.domain.model.SubscriptionGraphs.PROPERTY_ID;
import static dev.processplatform.process.graph.domain.model.SubscriptionGraphs.answering;
import static dev.processplatform.process.graph.domain.model.SubscriptionGraphs.asking;
import static dev.processplatform.process.graph.domain.model.SubscriptionGraphs.binding;
import static dev.processplatform.process.graph.domain.model.SubscriptionGraphs.recipients;
import static dev.processplatform.process.graph.domain.model.SubscriptionGraphs.sequence;
import static dev.processplatform.process.graph.domain.model.SubscriptionGraphs.subscribing;
import static dev.processplatform.process.graph.domain.model.SubscriptionGraphs.subscription;
import static dev.processplatform.process.graph.domain.model.SubscriptionGraphs.waitingFor;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import dev.processplatform.process.graph.domain.model.CorrelationGraphs;
import dev.processplatform.process.graph.domain.model.CorrelationResult;
import dev.processplatform.process.graph.domain.model.Declarations;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.MessageCorrelation.Recipients;
import dev.processplatform.process.graph.domain.model.MessageGraphs;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.RunDriver;
import dev.processplatform.process.graph.domain.model.RunEffect;
import dev.processplatform.process.graph.domain.model.RunKeyCriterion;
import dev.processplatform.process.graph.domain.model.RunKeyCriterion.Binding;
import dev.processplatform.process.graph.domain.model.RunRefusal;
import dev.processplatform.process.graph.domain.model.ScriptedExpressions;
import dev.processplatform.process.graph.domain.model.SignalGraphs;

/** A correlação por contexto e por predicado (BPMN 2.0, 8.3.2 e 13.2.3). */
final class ContextCorrelationCases {

  private ContextCorrelationCases() {
  }

  static List<ConformanceCase> all() {
    return List.of(
        new ConformanceCase("02:02-079",
            "Todos os predicados sobre a mensagem precisam ser atendidos",
            ContextCorrelationCases::requiresEveryPredicateOnTheMessage),
        new ConformanceCase("02:02-090",
            "Os dados do processo decidem o critério do casamento",
            ContextCorrelationCases::matchesAgainstTheDataOfTheProcess),
        new ConformanceCase("02:02-093",
            "A mudança nos dados muda a condição de correlação",
            ContextCorrelationCases::changesTheConditionWithTheData),
        new ConformanceCase("02:02-118",
            "A chave composta é calculada pelos dados e segue as mudanças",
            ContextCorrelationCases::computesTheWholeCompositeKey),
        new ConformanceCase("02:02-119",
            "Cada vínculo preenche a propriedade dele com a própria expressão",
            ContextCorrelationCases::fillsEachPropertyWithItsBinding),
        new ConformanceCase("02:02-126",
            "Na criação, a chave sem vínculo aceita qualquer mensagem, e a "
                + "com vínculo já é calculada",
            ContextCorrelationCases::initializesTheKeysOnCreation),
        new ConformanceCase("02:02-127",
            "O dado que muda atualiza a chave com que a mensagem é confrontada",
            ContextCorrelationCases::updatesTheKeyWhenTheDataChanges),
        new ConformanceCase("02:02-128",
            "A nova mudança troca o critério de uma espera já aberta",
            ContextCorrelationCases::changesTheCriterionOfAnOpenWait),
        new ConformanceCase("07:07-237",
            "A mesma mensagem serve a várias tarefas de recebimento",
            ContextCorrelationCases::passesTheMessageToManyReceiveTasks),
        new ConformanceCase("08:08-197",
            "Por predicado, toda instância que serve recebe, e só ela",
            ContextCorrelationCases::reachesEveryInstanceThatMatches),
        new ConformanceCase("10:10-325",
            "A borda de mensagem correlaciona como a tarefa de recebimento",
            ContextCorrelationCases::correlatesTheBoundaryLikeTheTask),
        new ConformanceCase("11:11-153",
            "Dentro de um subprocesso, a captura de mensagem correlaciona "
                + "como a tarefa de recebimento",
            ContextCorrelationCases::correlatesInsideASubprocess));
  }

  private static Map<String, Object> paid(int code) {
    return Map.of("codigo", code);
  }

  private static Map<String, Object> paid(int code, String store) {
    return Map.of("codigo", code, "loja", store);
  }

  private static CorrelationResult resultOf(RunDriver run,
      Map<String, Object> payload) {
    return recipients(PAID, payload, run).result();
  }

  private static Binding bindingOf(RunDriver run) {
    return run.messageWaits().getFirst().keys().getFirst().binding();
  }

  /** Duas etapas informam o número: a segunda corrige o da primeira. */
  private static RunDriver correcting(Node... after) {
    Declarations latest = subscribing(CorrelationGraphs.orderOnly(),
        subscription("sub", KEY_ID, binding(PROPERTY_ID, "ultimo")));
    List<Node> steps = new ArrayList<>(
        List.of(asking(), asking("u")));
    steps.addAll(List.of(after));
    return RunDriver.started(
        MessageGraphs.sequence(steps.toArray(Node[]::new))
            .withDeclarations(latest),
        latestNumber());
  }

  private static ScriptedExpressions latestNumber() {
    return new ScriptedExpressions().computing("ultimo",
        scope -> ScriptedExpressions.read(
            scope.steps().containsKey("u") ? "etapas.u.numero" : NUMBER_PATH,
            scope));
  }

  private static void requiresEveryPredicateOnTheMessage() {
    RunDriver run = RunDriver.started(
        MessageGraphs.sequence(asking(), receiving("r", "pago"))
            .withDeclarations(subscribing(CorrelationGraphs.declarations(),
                subscription("s1", KEY_ID,
                    binding(PROPERTY_ID, NUMBER_PATH)),
                subscription("s2", "key-loja",
                    binding("prop-loja", "loja")))),
        new ScriptedExpressions().returning("loja", "centro"));
    run.apply(answering(ASKING, 7));

    Recipients<RunDriver> both = recipients(PAID, paid(7, "centro"), run);
    Recipients<RunDriver> one = recipients(PAID, paid(7, "norte"), run);

    assertEquals(List.of(run), both.all());
    assertEquals(List.of(ORDER_KEY, STORE_KEY), both.predicateKeys());
    assertEquals(List.of(), one.all());
    assertEquals(CorrelationResult.MISMATCHED, one.result());
  }

  private static void matchesAgainstTheDataOfTheProcess() {
    RunDriver run = waitingFor(7);

    assertEquals(Binding.CONTEXT, bindingOf(run));
    assertEquals(CorrelationResult.MATCHED, resultOf(run, paid(7)));
    assertEquals(CorrelationResult.UNMATCHED, resultOf(run, paid(8)));
    run.apply(payment("r", 7));

    assertEquals(List.of("next"), run.refs());
  }

  private static void changesTheConditionWithTheData() {
    RunDriver run = correcting(receiving("r", "pago"));

    run.apply(answering(ASKING, 7));
    run.apply(answering("u", 9));

    assertEquals(CorrelationResult.UNMATCHED, resultOf(run, paid(7)));
    assertEquals(CorrelationResult.MATCHED, resultOf(run, paid(9)));
  }

  private static void computesTheWholeCompositeKey() {
    RunDriver run = RunDriver.started(
        MessageGraphs.sequence(asking(), receiving("r", "pago"))
            .withDeclarations(composite()),
        new ScriptedExpressions().returning("loja", "centro"));
    assertEquals(Map.of(), run.state().keys().getFirst().values());

    run.apply(answering(ASKING, 7));

    assertEquals(CorrelationResult.MATCHED,
        resultOf(run, paid(7, "centro")));
    assertEquals(CorrelationResult.UNMATCHED,
        resultOf(run, paid(7, "norte")));
  }

  /** A chave do número com a loja, cada um com o próprio vínculo. */
  private static Declarations composite() {
    Declarations declared = CorrelationGraphs.declaring(
        CorrelationGraphs.declarations().correlationProperties(),
        CorrelationGraphs.key("k", "Pedido e loja", PROPERTY_ID,
            "prop-loja"));
    return subscribing(declared,
        subscription("sub", "k", binding("prop-loja", "loja"),
            binding(PROPERTY_ID, NUMBER_PATH)));
  }

  private static void fillsEachPropertyWithItsBinding() {
    RunDriver run = RunDriver.started(
        MessageGraphs.sequence(asking(), receiving("r", "pago"))
            .withDeclarations(composite()),
        new ScriptedExpressions().returning("loja", "centro"));

    run.apply(answering(ASKING, 7));

    assertEquals(Map.of(PROPERTY_ID, 7.0, "prop-loja", "centro"),
        run.state().keys().getFirst().values());
  }

  private static void initializesTheKeysOnCreation() {
    RunDriver run = RunDriver.started(
        MessageGraphs.sequence(receiving("r", "pago"))
            .withDeclarations(subscribing(CorrelationGraphs.declarations(),
                subscription("sub", "key-loja",
                    binding("prop-loja", "loja")))),
        new ScriptedExpressions().returning("loja", "centro"));

    assertEquals(List.of(Binding.OPEN, Binding.CONTEXT),
        run.messageWaits().getFirst().keys().stream()
            .map(RunKeyCriterion::binding).toList());
    assertEquals(List.of(run),
        recipients(PAID, paid(1, "centro"), run).all());
    assertEquals(List.of(run),
        recipients(PAID, paid(2, "centro"), run).all());
    assertEquals(List.of(), recipients(PAID, paid(1, "norte"), run).all());
  }

  private static void updatesTheKeyWhenTheDataChanges() {
    RunDriver run = correcting(receiving("r", "pago"));

    run.apply(answering(ASKING, 7));
    assertEquals(Map.of(PROPERTY_ID, 7.0),
        run.state().keys().getFirst().values());
    run.apply(answering("u", 9));

    assertEquals(RunEffect.KeyOrigin.CONTEXT,
        run.effect(RunEffect.CorrelationUpdated.class).origin());
    assertEquals(RunRefusal.CORRELATION_MISMATCH,
        run.refuse(payment("r", 7)).code());
    run.apply(payment("r", 9));
    run.assertFinishedWith("Concluído");
  }

  private static void changesTheCriterionOfAnOpenWait() {
    RunDriver run = RunDriver.started(
        SignalGraphs.parallel(List.of(asking(), asking("u"), task("fim")),
            List.of(receiving("r", "pago"), task("next")))
            .withDeclarations(subscribing(CorrelationGraphs.orderOnly(),
                subscription("sub", KEY_ID,
                    binding(PROPERTY_ID, "ultimo")))),
        latestNumber());

    run.apply(answering(ASKING, 7));
    assertEquals(CorrelationResult.MATCHED, resultOf(run, paid(7)));
    run.apply(answering("u", 9));

    assertEquals(CorrelationResult.UNMATCHED, resultOf(run, paid(7)));
    assertEquals(CorrelationResult.MATCHED, resultOf(run, paid(9)));
  }

  private static void passesTheMessageToManyReceiveTasks() {
    RunDriver first = waitingFor(7);
    RunDriver second = waitingFor(7);

    Recipients<RunDriver> receiving = recipients(PAID, paid(7), first,
        second);
    receiving.all().forEach(run -> run.apply(payment("r", 7)));

    assertEquals(List.of(first, second), receiving.all());
    assertEquals(List.of("next"), first.refs());
    assertEquals(List.of("next"), second.refs());
  }

  private static void reachesEveryInstanceThatMatches() {
    RunDriver first = waitingFor(7);
    RunDriver other = waitingFor(8);
    RunDriver second = waitingFor(7);

    assertEquals(List.of(first, second),
        recipients(PAID, paid(7), first, other, second).all());
    assertEquals(List.of(), recipients(PAID, paid(9), first, other, second)
        .all());
  }

  private static void correlatesTheBoundaryLikeTheTask() {
    Graph guarded = MessageGraphs.guarded(asking("u"),
        catching("b", "u", "pago")).withDeclarations(
            subscribing(CorrelationGraphs.orderOnly(), subscription("sub",
                KEY_ID, binding(PROPERTY_ID, "numero"))));
    ScriptedExpressions seven = new ScriptedExpressions()
        .returning("numero", 7);
    RunDriver first = RunDriver.started(guarded, seven);
    RunDriver second = RunDriver.started(guarded, seven);

    assertEquals(RunRefusal.CORRELATION_MISMATCH,
        first.refuse(payment("u", 8)).code());
    Recipients<RunDriver> receiving = recipients(PAID, paid(7), first,
        second);
    assertEquals(List.of(first, second), receiving.all());
    receiving.all().forEach(run -> run.apply(payment("u", 7)));

    assertEquals(List.of("r-b"), first.refs());
    assertEquals(List.of("r-b"), second.refs());
  }

  private static void correlatesInsideASubprocess() {
    for (Node awaiting : List.of(receiving("r", "pago"),
        waiting("r", "pago"))) {
      RunDriver run = RunDriver.started(sequence(asking(),
          subprocess("sp", MessageGraphs.sequence(awaiting)), task("next")));
      run.apply(answering(ASKING, 7));

      assertEquals(Binding.CONTEXT, bindingOf(run));
      assertEquals(RunRefusal.CORRELATION_MISMATCH,
          run.refuse(payment("sp/r", 8)).code());
      run.apply(received("sp/r", PAID, paid(7)));

      assertEquals(List.of("next"), run.refs());
      run.apply(complete("next"));
      run.assertFinishedWith("Concluído");
    }
  }
}
