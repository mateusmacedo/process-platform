package dev.processplatform.process.graph.conformance;

import static dev.processplatform.process.graph.conformance.ConformanceFixtures.chain;
import static dev.processplatform.process.graph.conformance.ConformanceFixtures.recording;
import static dev.processplatform.process.graph.domain.model.RunDriver.complete;
import static dev.processplatform.process.graph.domain.model.RunGraphs.field;
import static dev.processplatform.process.graph.domain.model.RunGraphs.list;
import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.RunGraphs.withFields;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.RunDriver;
import dev.processplatform.process.graph.domain.model.RunEffect;
import dev.processplatform.process.graph.domain.model.RunEvent;
import dev.processplatform.process.graph.domain.model.RunOpenStep;
import dev.processplatform.process.graph.domain.model.RunOpenSteps;
import dev.processplatform.process.graph.domain.model.ScriptedExpressions;

final class MultiInstanceCases {

  private static final List<String> ITEMS = List.of("a", "b", "c");

  private MultiInstanceCases() {
  }

  static List<ConformanceCase> all() {
    return List.of(
        new ConformanceCase("08:08-137",
            "Só depois de todas as instâncias sai uma única ficha do bloco",
            MultiInstanceCases::releasesOneTokenAfterEveryInstance),
        new ConformanceCase("08:08-243",
            "O número de instâncias é avaliado uma só vez, na chegada",
            MultiInstanceCases::evaluatesTheNumberOfInstancesOnce),
        new ConformanceCase("08:08-244",
            "Em sequência, a instância seguinte só abre depois da anterior",
            MultiInstanceCases::opensTheNextOnlyAfterThePrevious),
        new ConformanceCase("08:08-250",
            "Concluir as instâncias não lança nenhum evento",
            MultiInstanceCases::throwsNoEventWhileTheInstancesFinish),
        new ConformanceCase("08:08-258",
            "A coleção de entrada produz a coleção de saída, na mesma ordem",
            MultiInstanceCases::producesAnOutputCollection),
        new ConformanceCase("08:08-261",
            "Os itens da coleção decidem as instâncias, cada uma com o seu",
            MultiInstanceCases::createsOneInstancePerItem),
        new ConformanceCase("08:08-265",
            "Cada resultado vai à posição do item, mesmo fora de ordem",
            MultiInstanceCases::writesEachResultInThePositionOfItsItem),
        new ConformanceCase("08:08-111",
            "O teto igual ao total abre todas as instâncias; o de um, uma só",
            RepetitionCases::opensAllAtOnceOrOneAtATime),
        new ConformanceCase("08:08-145",
            "A atividade inteira e cada instância leem os próprios atributos",
            RepetitionCases::readsTheAttributesOfTheWholeAndOfEachInstance),
        new ConformanceCase("08:08-245",
            "Em paralelo, cem instâncias abrem no mesmo passo",
            RepetitionCases::opensAHundredInstancesInTheSameStep),
        new ConformanceCase("08:08-245",
            "A tarefa que se repete em paralelo abre todas as instâncias",
            AttendedRepetitionCases::opensEveryInstanceInParallel),
        new ConformanceCase("08:08-241",
            "A tarefa que se repete em sequência abre uma de cada vez",
            AttendedRepetitionCases::opensOneInstanceAtATimeInSequence),
        new ConformanceCase("08:08-265",
            "Cada resposta da tarefa vai à posição da instância dela",
            AttendedRepetitionCases::writesEachAnswerInThePositionOfItsInstance),
        new ConformanceCase("08:08-261",
            "Cada candidato da aprovação ganha uma instância só dele",
            AttendedRepetitionCases::opensOneInstancePerCandidateOnlyForThem),
        new ConformanceCase("08:08-246",
            "Basta a primeira resposta: as demais saem e a ficha segue",
            AttendedRepetitionCases::theFirstAnswerIsEnough),
        new ConformanceCase("08:08-257",
            "A condição lê os pareceres já dados: dois de três aprovam",
            AttendedRepetitionCases::twoOutOfThreeApprove),
        new ConformanceCase("08:08-243",
            "A lista vazia conclui a tarefa na hora, com listas vazias",
            AttendedRepetitionCases::theEmptyListConcludesTheStepAtOnce),
        new ConformanceCase("08:08-242",
            "O número que não é um inteiro de 0 a 100 para a etapa",
            AttendedRepetitionCases::theNumberOutOfTheRuleStopsTheStep));
  }

  private static void releasesOneTokenAfterEveryInstance() {
    RunDriver run = ordered(3);

    run.apply(complete("fe")).apply(complete("fe"));
    assertEquals(List.of("fe"), run.refs());

    run.apply(complete("fe"));
    assertEquals(List.of("after"), run.refs());
  }

  private static void evaluatesTheNumberOfInstancesOnce() {
    Node each = node("fe", NodeKind.FOR_EACH).with(NodeField.SOURCE, "lista");
    List<String> evaluated = new ArrayList<>();
    ScriptedExpressions rules = recording(new ScriptedExpressions(),
        evaluated, "lista", ITEMS);
    RunDriver run = RunDriver.started(chain(each, task("after")), rules);

    run.apply(complete("fe")).apply(complete("fe")).apply(complete("fe"));

    assertEquals(List.of("after"), run.refs());
    assertEquals(List.of("lista"), evaluated);
  }

  private static void opensTheNextOnlyAfterThePrevious() {
    RunDriver run = ordered(1);
    assertEquals(List.of(0), openIndexes(run));

    run.apply(complete("fe"));
    assertEquals(List.of(1), openIndexes(run));

    run.apply(complete("fe"));
    assertEquals(List.of(2), openIndexes(run));
  }

  private static void throwsNoEventWhileTheInstancesFinish() {
    RunDriver run = ordered(3);

    run.apply(complete("fe"));
    assertEquals(List.of(RunEffect.StepResolved.class), effectTypes(run));

    run.apply(complete("fe"));
    assertEquals(List.of(RunEffect.StepResolved.class), effectTypes(run));

    run.apply(complete("fe"));
    assertEquals(
        List.of(RunEffect.StepResolved.class, RunEffect.StepOpened.class),
        effectTypes(run));
  }

  private static void producesAnOutputCollection() {
    RunDriver run = ordered(1);

    run.apply(complete("fe", Map.of("nota", "10")))
        .apply(complete("fe", Map.of("nota", "20")))
        .apply(complete("fe", Map.of("nota", "30")));

    assertEquals(Map.of("nota", List.of(10.0, 20.0, 30.0)),
        run.values("fe"));
  }

  private static void createsOneInstancePerItem() {
    RunDriver run = ordered(3);

    assertEquals(
        List.of(new RunOpenStep.Item(0, "a"), new RunOpenStep.Item(1, "b"),
            new RunOpenStep.Item(2, "c")),
        open(run).stream().map(RunOpenStep::item).toList());
  }

  private static void writesEachResultInThePositionOfItsItem() {
    RunDriver run = ordered(3);
    Map<Integer, String> tokens = open(run).stream().collect(Collectors
        .toMap(step -> step.item().index(), RunOpenStep::token));

    run.apply(graded(tokens.get(2), "30"))
        .apply(graded(tokens.get(0), "10"))
        .apply(graded(tokens.get(1), "20"));

    assertEquals(Map.of("nota", List.of(10.0, 20.0, 30.0)),
        run.values("fe"));
  }

  private static RunEvent graded(String token, String grade) {
    return new RunEvent.Complete("fe", token, Map.of("nota", grade), null);
  }

  private static Graph overItems(int maxConcurrency) {
    Node order = withFields(task("pedido"),
        list("itens", "text").withKey("itens"));
    Node each = withFields(node("fe", NodeKind.FOR_EACH)
        .with(NodeField.SOURCE, "etapas.pedido.itens")
        .with(NodeField.MAX_CONCURRENCY, (double) maxConcurrency),
        field("nota", "number").withKey("nota"));
    return chain(order, each, task("after"));
  }

  private static RunDriver ordered(int maxConcurrency) {
    return RunDriver.started(overItems(maxConcurrency))
        .apply(complete("pedido", Map.of("itens", ITEMS)));
  }

  private static List<RunOpenStep> open(RunDriver run) {
    return RunOpenSteps.of(run.plan(), run.state(),
        new ScriptedExpressions());
  }

  private static List<Integer> openIndexes(RunDriver run) {
    return open(run).stream().map(step -> step.item().index()).toList();
  }

  private static List<Class<?>> effectTypes(RunDriver run) {
    List<Class<?>> types = new ArrayList<>();
    for (RunEffect effect : run.effects()) {
      types.add(effect.getClass());
    }
    return types;
  }
}
