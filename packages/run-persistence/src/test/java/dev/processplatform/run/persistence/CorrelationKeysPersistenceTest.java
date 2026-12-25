package dev.processplatform.run.persistence;

import static dev.processplatform.run.persistence.MockedDynamo.CONFIG;
import static dev.processplatform.run.persistence.MockedDynamo.await;
import static dev.processplatform.run.persistence.RunSamples.WORKSPACE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.ActivityField;
import dev.processplatform.process.graph.domain.model.MessageCorrelation.Candidate;
import dev.processplatform.process.graph.domain.model.ResumeEntry;
import dev.processplatform.process.graph.domain.model.RunCorrelationKey;
import dev.processplatform.process.graph.domain.model.RunKeyCriterion;
import dev.processplatform.process.graph.domain.model.RunKeyCriterion.Binding;
import dev.processplatform.process.graph.domain.model.RunKeyOwner;
import dev.processplatform.process.graph.domain.model.RunKeyType;
import dev.processplatform.process.graph.domain.model.RunKeyValue;
import dev.processplatform.process.graph.domain.model.StepAssignee;
import dev.processplatform.run.core.domain.model.ActivationId;
import dev.processplatform.run.core.domain.model.Actor;
import dev.processplatform.run.core.domain.model.Authorship;
import dev.processplatform.run.core.domain.model.AwaitedKey;
import dev.processplatform.run.core.domain.model.IdempotencyKey;
import dev.processplatform.run.core.domain.model.InterpreterEffect.CorrelationKeys;
import dev.processplatform.run.core.domain.model.InterpreterEffect.MessageListeners;
import dev.processplatform.run.core.domain.model.MessageListener;
import dev.processplatform.run.core.domain.model.MessageSubscription;
import dev.processplatform.run.core.domain.model.MessageTarget;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.RunId;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.Put;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;
import software.amazon.awssdk.services.dynamodb.model.QueryResponse;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;

/**
 * As chaves de correlação na tabela: o valor na execução, o que a inscrição
 * exige, com o dono, e a entrada da migração.
 */
class CorrelationKeysPersistenceTest {

  private static final RunCorrelationKey ORDER = new RunCorrelationKey(
      "key-pedido", "Pedido",
      List.of(new RunCorrelationKey.Part("prop-numero", "Número",
          new RunKeyType(ActivityField.Type.NUMBER, List.of()),
          "mensagem.numero"),
          new RunCorrelationKey.Part("prop-loja", "Loja",
              new RunKeyType(null,
                  List.of(ActivityField.of("codigo", "Código",
                      ActivityField.Type.TEXT, true),
                      ActivityField.choice("porte", "Porte", false,
                          List.of("P", "G")))),
              "mensagem.loja")));
  private static final Map<String, Object> VALUES = Map.of("prop-numero", 7.0,
      "prop-loja", Map.of("codigo", "SP-1"));
  private static final AwaitedKey FREE = new AwaitedKey(
      new RunKeyCriterion(ORDER, Binding.OPEN, Map.of(), List.of()), null);
  private static final AwaitedKey OWNED = new AwaitedKey(
      new RunKeyCriterion(ORDER, Binding.FILLED, VALUES, List.of()),
      RunKeyOwner.RUN);
  private static final RunKeyValue FILLED = new RunKeyValue(RunKeyOwner.RUN,
      "key-pedido", VALUES, List.of());
  private static final RunKeyValue WITHOUT_VALUE = new RunKeyValue(
      new RunKeyOwner(RunKeyOwner.Kind.RUN, "sub"), "key-loja", Map.of(),
      List.of("Código da loja"));

  /** A chave que a execução calcula pelos dados do processo. */
  private static AwaitedKey fromContext(Map<String, Object> values) {
    return new AwaitedKey(
        new RunKeyCriterion(ORDER, Binding.CONTEXT, values, List.of()),
        RunKeyOwner.RUN);
  }

  private static Authorship bySystem(String cause) {
    return new Authorship(WORKSPACE, Actor.system(), new IdempotencyKey(cause),
        MockedDynamo.NOW);
  }

  private static MessageListener awaiting(AwaitedKey key) {
    return new MessageListener(new MessageSubscription("esperar", "token-3",
        "pagamento", List.of(key)), "Esperar", Optional.empty());
  }

  private static ProcessRun awaitingWith(AwaitedKey key) {
    return RunSamples.activeRun().project(
        new MessageListeners(List.of(awaiting(key))), bySystem("evt-1"))
        .state();
  }

  private static ProcessRun stored(ProcessRun run) {
    return RunItem.toRun(RunItem.of(WORKSPACE, run, RunSamples.STORED));
  }

  private static List<TransactWriteItem> writesOf(ProcessRun run) {
    return MessageSubscriptionItems.writes(CONFIG.value(), WORKSPACE, run);
  }

  @Test
  void keepsTheValuesOfTheKeysWithTheirOwner() {
    List<RunKeyValue> keys = List.of(FILLED, WITHOUT_VALUE);
    ProcessRun run = RunSamples.activeRun()
        .project(new CorrelationKeys(keys), bySystem("evt-1")).state();

    assertEquals(keys, stored(run).correlationKeys());
  }

  @Test
  void theRunWithoutKeysHasNoneInTheItem() {
    Map<String, AttributeValue> item = RunItem.of(WORKSPACE,
        RunSamples.activeRun(), RunSamples.STORED);

    assertFalse(item.containsKey("correlationKeys"));
    assertEquals(List.of(), RunItem.toRun(item).correlationKeys());
  }

  @Test
  void theSubscriptionIsEnoughToMatchTheMessageWithoutTheRun() {
    ProcessRun run = awaitingWith(OWNED);
    Map<String, AttributeValue> written = writesOf(run).getFirst().put()
        .item();
    MockedDynamo dynamo = new MockedDynamo();
    when(dynamo.client.query(any(QueryRequest.class)))
        .thenReturn(CompletableFuture.completedFuture(
            QueryResponse.builder().items(List.of(written)).build()));

    List<Candidate<MessageTarget>> found = await(
        new DynamoMessageWaits(dynamo.client, CONFIG).awaiting(WORKSPACE,
            "pagamento"));

    assertEquals(List.of(new Candidate<>(
        new MessageTarget(new RunId("r-1"), new ActivationId("token-3")),
        List.of(OWNED.criterion()))), found);
    assertEquals(List.of(OWNED),
        CorrelationEntries.awaitedKeys(written.get("keys").s()));
  }

  @Test
  void theSubscriptionIsWrittenAgainWhenTheKeyGetsAValue() {
    ProcessRun read = stored(awaitingWith(FREE));

    List<TransactWriteItem> writes = writesOf(read.project(
        new MessageListeners(List.of(awaiting(OWNED))), bySystem("evt-2"))
        .state());

    assertEquals(1, writes.size());
    assertEquals("r-1#token-3", writes.getFirst().put().item().get("sk").s());
    assertEquals(List.of(), writesOf(read));
  }

  @Test
  void theKeyComputedFromTheDataKeepsWhereItComesFrom() {
    AwaitedKey computed = fromContext(VALUES);
    ProcessRun run = awaitingWith(computed);

    assertEquals(List.of(awaiting(computed)),
        stored(run).messages().current());
    assertEquals(List.of(computed), CorrelationEntries.awaitedKeys(
        writesOf(run).getFirst().put().item().get("keys").s()));
  }

  @Test
  void theDataThatChangeTheKeyWriteTheSubscriptionWithTheRun() {
    Map<String, Object> latest = Map.of("prop-numero", 8.0, "prop-loja",
        Map.of("codigo", "SP-2"));
    RunKeyValue changed = new RunKeyValue(RunKeyOwner.RUN, "key-pedido",
        latest, List.of());
    MockedDynamo dynamo = new MockedDynamo();
    dynamo.acceptsWrites();
    ProcessRun read = stored(awaitingWith(fromContext(VALUES)));

    await(dynamo.runs().save(WORKSPACE,
        read.project(new CorrelationKeys(List.of(changed)), bySystem("evt-2"))
            .andThen(run -> run.project(
                new MessageListeners(List.of(awaiting(fromContext(latest)))),
                bySystem("evt-2"))),
        RunSamples.context(Actor.system(), "evt-2")));

    List<Map<String, AttributeValue>> written = dynamo.puts().stream()
        .map(Put::item).toList();
    assertEquals(List.of("RUN", "r-1#token-3", "RUN#r-1"),
        written.stream().map(item -> item.get("sk").s()).toList());
    assertEquals(List.of(changed),
        RunItem.toRun(written.get(0)).correlationKeys());
    assertEquals(List.of(fromContext(latest)),
        CorrelationEntries.awaitedKeys(written.get(1).get("keys").s()));
  }

  @Test
  void theEntryOfTheMigratedRunKeepsTheKeys() {
    ResumeEntry entry = new ResumeEntry("t1", "token-1", 2, List.of(),
        Map.of(), Map.of(), StepAssignee.CARD_ASSIGNEE, null, null, Map.of(),
        List.of(FILLED));

    assertEquals(List.of(FILLED), MigrationVerdicts
        .resumeOf(MigrationVerdicts.resume(entry)).keys());
  }
}
