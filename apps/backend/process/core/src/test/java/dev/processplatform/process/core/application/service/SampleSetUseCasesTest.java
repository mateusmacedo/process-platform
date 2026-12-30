package dev.processplatform.process.core.application.service;

import static dev.processplatform.process.core.application.service.Scenario.CLOCK;
import static dev.processplatform.process.core.application.service.Scenario.NOW;
import static dev.processplatform.process.core.application.service.Scenario.OTHER;
import static dev.processplatform.process.core.application.service.Scenario.WS;
import static dev.processplatform.process.core.application.service.Scenario.await;
import static dev.processplatform.process.core.application.service.Scenario.failureOf;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;

import dev.processplatform.idempotency.IdempotencyKey;
import dev.processplatform.process.core.ProcessError;
import dev.processplatform.process.core.domain.model.CommandContext;
import dev.processplatform.process.core.domain.model.PersonId;
import dev.processplatform.process.core.domain.model.ProcessId;
import dev.processplatform.process.core.domain.model.SampleData;
import dev.processplatform.process.core.domain.model.SampleSet;
import dev.processplatform.process.core.domain.model.SampleSetId;
import dev.processplatform.process.core.domain.model.StoredSampleSet;
import io.smallrye.mutiny.Uni;

class SampleSetUseCasesTest {

  private static final PersonId BIA = new PersonId("p-bia");
  private static final ProcessId MISSING = new ProcessId("p-9");

  private final Scenario scenario = new Scenario();
  private final LosingSampleSets sets = new LosingSampleSets();
  private final AtomicInteger ids = new AtomicInteger();
  private final AtomicInteger replays = new AtomicInteger();

  SampleSetUseCasesTest() {
    sets.recordIn(scenario.receipts);
  }

  @Test
  void createsTheSetWithItsAuthorItsTimeAndTheFirstRevision() {
    ProcessId process = process("Admissão");

    SampleSet created = create(process, "Caso feliz", key("k-1", "h"));

    assertEquals(new SampleSet(new SampleSetId("s-1"), WS, process,
        "Caso feliz", FakeGrants.ANA, NOW, 1), created);
    assertEquals(new StoredSampleSet(created, "{\"Caso feliz\":1}"),
        read(process, created.id()));
    assertEquals(0, replays.get());
  }

  @Test
  void answersTheRepeatedCreationWithTheSetAlreadyCreated() {
    ProcessId process = process("Admissão");
    SampleSet first = create(process, "Caso", key("k-1", "h"));

    SampleSet again = create(process, "Caso", key("k-1", "h"));

    assertEquals(first, again);
    assertEquals(List.of(first), list(process));
    assertEquals(1, replays.get());
  }

  @Test
  void refusesTheCreationKeyUsedByAnotherRequest() {
    ProcessId process = process("Admissão");
    SampleSet first = create(process, "Caso", key("k-1", "h"));
    Uni<SampleSet> reused = createSet().execute(new CreateSampleSet.Command(WS,
        process, data("Outro"), key("k-1", "other")));

    assertEquals(ProcessError.Code.IDEMPOTENCY_KEY_REUSED, failureOf(reused));
    assertEquals(List.of(first), list(process));
  }

  @Test
  void answersTheCreationThatWasWrittenBeforeTheFailure() {
    ProcessId process = process("Admissão");
    sets.failAfterAdding = ProcessError.sampleSetNameTaken("nome repetido");

    SampleSet answered = create(process, "Caso", key("k-1", "h"));

    assertEquals(List.of(answered), list(process));
    assertEquals(1, replays.get());
  }

  @Test
  void keepsTheRefusalOfTheStoreWhenNothingWasWritten() {
    ProcessId process = process("Admissão");
    create(process, "Caso", key("k-1", "h"));
    Uni<SampleSet> repeatedName = createSet()
        .execute(new CreateSampleSet.Command(WS, process, data("Caso"),
            key("k-2", "h")));

    assertEquals(ProcessError.Code.SAMPLE_SET_NAME_TAKEN,
        failureOf(repeatedName));
    assertEquals(1, list(process).size());
  }

  @Test
  void listsTheSetsOfTheProcessInTheOrderOfTheName() {
    ProcessId process = process("Admissão");
    ProcessId neighbour = process("Demissão");
    SampleSet second = create(process, "Bravo", key("k-1", "h"));
    SampleSet first = create(process, "alfa", key("k-2", "h"));
    create(neighbour, "Aaa", key("k-3", "h"));

    assertEquals(List.of(first, second), list(process));
  }

  @Test
  void doesNotFindTheSetThroughAnotherProcess() {
    ProcessId process = process("Admissão");
    ProcessId neighbour = process("Demissão");
    SampleSet created = create(process, "Caso", key("k-1", "h"));
    Uni<StoredSampleSet> borrowed = readSet()
        .execute(new ReadSampleSet.Command(WS, neighbour, created.id()));

    assertEquals(ProcessError.Code.NOT_FOUND, failureOf(borrowed));
  }

  @Test
  void refusesEveryOperationOnAMissingProcess() {
    scenario.grants.allowAll(OTHER);
    ProcessId process = process("Admissão");
    SampleSet created = create(process, "Caso", key("k-1", "h"));
    List<Uni<?>> operations = List.of(
        createSet().execute(new CreateSampleSet.Command(WS, MISSING,
            data("Caso"), key("k-2", "h"))),
        listSets().execute(new ListSampleSets.Command(WS, MISSING)),
        listSets().execute(new ListSampleSets.Command(OTHER, process)),
        readSet().execute(
            new ReadSampleSet.Command(WS, MISSING, created.id())),
        replaceSet().execute(new ReplaceSampleSet.Command(WS, MISSING,
            created.id(), 1, data("Novo"), key("k-3", "h"))),
        removeSet().execute(new RemoveSampleSet.Command(WS, MISSING,
            created.id(), 1, key("k-4", "h"))));

    operations.forEach(operation -> assertEquals(ProcessError.Code.NOT_FOUND,
        failureOf(operation)));
  }

  @Test
  void replacesTheSetOverTheReadRevisionWithTheAuthorOfTheChange() {
    ProcessId process = process("Admissão");
    SampleSet created = create(process, "Caso", key("k-1", "h"));
    ReplaceSampleSet byBia = new ReplaceSampleSet(
        new FakeGrants(BIA).allowAll(WS), scenario.definitions, sets, CLOCK,
        scenario.receipts);

    SampleSet changed = await(byBia.execute(
        replacement(process, created.id(), 1, "Novo", key("k-2", "h"))));

    assertEquals(new SampleSet(created.id(), WS, process, "Novo", BIA, NOW, 2),
        changed);
    assertEquals(new StoredSampleSet(changed, "{\"Novo\":1}"),
        read(process, created.id()));
  }

  @Test
  void refusesToReplaceOverAStaleRevision() {
    ProcessId process = process("Admissão");
    SampleSet created = create(process, "Caso", key("k-1", "h"));
    Uni<SampleSet> stale = replaceSet().execute(
        replacement(process, created.id(), 7, "Novo", key("k-2", "h")));

    assertEquals(ProcessError.Code.PRECONDITION_FAILED, failureOf(stale));
    assertEquals(created, read(process, created.id()).set());
  }

  @Test
  void answersTheRepeatedReplacementWithoutCountingAnotherRevision() {
    ProcessId process = process("Admissão");
    SampleSet created = create(process, "Caso", key("k-1", "h"));
    ReplaceSampleSet.Command command = replacement(process, created.id(), 1,
        "Novo", key("k-2", "h"));
    SampleSet changed = await(replaceSet().execute(command));

    SampleSet again = await(replaceSet().execute(command));

    assertEquals(changed, again);
    assertEquals(2, read(process, created.id()).set().revision());
    assertEquals(1, replays.get());
  }

  @Test
  void refusesToReplaceOrRemoveASetThatDoesNotExist() {
    ProcessId process = process("Admissão");
    SampleSetId unknown = new SampleSetId("s-9");
    Uni<SampleSet> replaced = replaceSet().execute(
        replacement(process, unknown, 1, "Novo", key("k-1", "h")));
    Uni<Void> removed = removeSet().execute(new RemoveSampleSet.Command(WS,
        process, unknown, 1, key("k-2", "h")));

    assertEquals(ProcessError.Code.NOT_FOUND, failureOf(replaced));
    assertEquals(ProcessError.Code.NOT_FOUND, failureOf(removed));
  }

  @Test
  void removesTheSetAndAnswersTheRepetitionAfterItIsGone() {
    ProcessId process = process("Admissão");
    SampleSet created = create(process, "Caso", key("k-1", "h"));
    RemoveSampleSet.Command command = new RemoveSampleSet.Command(WS, process,
        created.id(), 1, key("k-2", "h"));
    await(removeSet().execute(command));

    await(removeSet().execute(command));

    assertEquals(List.of(), list(process));
    assertEquals(1, replays.get());
  }

  @Test
  void refusesToRemoveOverAStaleRevision() {
    ProcessId process = process("Admissão");
    SampleSet created = create(process, "Caso", key("k-1", "h"));
    Uni<Void> stale = removeSet().execute(new RemoveSampleSet.Command(WS,
        process, created.id(), 7, key("k-2", "h")));

    assertEquals(ProcessError.Code.PRECONDITION_FAILED, failureOf(stale));
    assertEquals(List.of(created), list(process));
  }

  private ProcessId process(String name) {
    return scenario.create(name).id();
  }

  private CommandKey key(String key, String hash) {
    return new CommandKey(new IdempotencyKey(key), hash, hash + "-path",
        replays::incrementAndGet);
  }

  private static SampleData data(String name) {
    return new SampleData(name, "{\"" + name + "\":1}", 1);
  }

  private SampleSet create(ProcessId process, String name, CommandKey key) {
    return await(createSet().execute(
        new CreateSampleSet.Command(WS, process, data(name), key)));
  }

  private static ReplaceSampleSet.Command replacement(ProcessId process,
      SampleSetId set, long expected, String name, CommandKey key) {
    return new ReplaceSampleSet.Command(WS, process, set, expected, data(name),
        key);
  }

  private StoredSampleSet read(ProcessId process, SampleSetId set) {
    return await(
        readSet().execute(new ReadSampleSet.Command(WS, process, set)));
  }

  private List<SampleSet> list(ProcessId process) {
    return await(listSets().execute(new ListSampleSets.Command(WS, process)));
  }

  private CreateSampleSet createSet() {
    return new CreateSampleSet(scenario.grants, scenario.definitions, sets,
        CLOCK, () -> new SampleSetId("s-" + ids.incrementAndGet()),
        scenario.receipts);
  }

  private ReplaceSampleSet replaceSet() {
    return new ReplaceSampleSet(scenario.grants, scenario.definitions, sets,
        CLOCK, scenario.receipts);
  }

  private RemoveSampleSet removeSet() {
    return new RemoveSampleSet(scenario.grants, scenario.definitions, sets,
        scenario.receipts);
  }

  private ReadSampleSet readSet() {
    return new ReadSampleSet(scenario.grants, scenario.definitions, sets);
  }

  private ListSampleSets listSets() {
    return new ListSampleSets(scenario.grants, scenario.definitions, sets);
  }

  private static final class LosingSampleSets extends InMemorySampleSets {

    private RuntimeException failAfterAdding;

    @Override
    public Uni<Void> add(StoredSampleSet added, CommandContext context) {
      Uni<Void> written = super.add(added, context);
      if (failAfterAdding == null) {
        return written;
      }
      return written
          .chain(() -> Uni.createFrom().<Void>failure(failAfterAdding));
    }
  }
}
