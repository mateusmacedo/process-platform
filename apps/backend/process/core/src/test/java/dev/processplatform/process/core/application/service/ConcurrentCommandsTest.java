package dev.processplatform.process.core.application.service;

import static dev.processplatform.process.core.application.service.Scenario.CLOCK;
import static dev.processplatform.process.core.application.service.Scenario.WS;
import static dev.processplatform.process.core.application.service.Scenario.await;
import static dev.processplatform.process.core.application.service.Scenario.document;
import static dev.processplatform.process.core.application.service.Scenario.failureOf;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Instant;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;

import org.junit.jupiter.api.Test;

import dev.processplatform.idempotency.IdempotencyKey;
import dev.processplatform.process.core.ProcessError;
import dev.processplatform.process.core.domain.model.CommandContext;
import dev.processplatform.process.core.domain.model.Connection;
import dev.processplatform.process.core.domain.model.ConnectionChanges;
import dev.processplatform.process.core.domain.model.ConnectionId;
import dev.processplatform.process.core.domain.model.ConnectionSecret;
import dev.processplatform.process.core.domain.model.DestinationPolicy;
import dev.processplatform.process.core.domain.model.DraftRevisionId;
import dev.processplatform.process.core.domain.model.GraphValidator;
import dev.processplatform.process.core.domain.model.Partner;
import dev.processplatform.process.core.domain.model.PartnerExtensions;
import dev.processplatform.process.core.domain.model.PartnerId;
import dev.processplatform.process.core.domain.model.ProcessDefinition;
import dev.processplatform.process.core.domain.model.ProcessId;
import dev.processplatform.process.core.domain.model.ProcessSummary;
import dev.processplatform.process.core.domain.model.StoredDraft;
import dev.processplatform.process.core.domain.model.VersionConnections;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import dev.processplatform.process.graph.domain.model.TestActivities;
import io.smallrye.mutiny.Uni;

/**
 * Duas tentativas simultâneas do mesmo pedido: as duas leram a chave sem
 * recibo, e a vencedora grava enquanto a perdedora está na gravação dela.
 */
class ConcurrentCommandsTest {

  private static final String API = "https://api.example.com";
  private static final String TOKEN = "Bearer s3cr3t";

  private final InMemoryReceipts receipts = new InMemoryReceipts();
  private final Race race = new Race(receipts);
  private final RacingDefinitions definitions = new RacingDefinitions(receipts,
      race);
  private final InMemoryDraftDocuments drafts = new InMemoryDraftDocuments();
  private final RacingConnections connections = new RacingConnections(race);
  private final InMemoryConnectionSecrets secrets = new InMemoryConnectionSecrets();
  private final RacingPartners partners = new RacingPartners(race);
  private final RacingVersions versions = new RacingVersions(definitions,
      drafts, receipts, connections, partners, race);
  private final FakeGrants grants = new FakeGrants().allowAll(WS);
  private final AtomicInteger ids = new AtomicInteger();
  private final AtomicInteger replays = new AtomicInteger();

  ConcurrentCommandsTest() {
    connections.recordIn(receipts);
    partners.recordIn(receipts);
  }

  @Test
  void createsOneProcessAndDropsTheDocumentOfTheAttemptThatLost() {
    CreateProcess.Command command = newProcess(sameKey());
    AtomicReference<ProcessSummary> winner = new AtomicReference<>();
    race.winner(() -> winner.set(await(createProcess().execute(command))));

    ProcessSummary answered = await(createProcess().execute(command));

    assertEquals(winner.get(), answered);
    assertEquals(1,
        await(definitions.list(WS, false, null)).items().size());
    assertEquals(1, drafts.size());
    assertNotNull(drafts.get(WS, answered.id(), answered.draftRevision().id()));
    assertEquals(1, replays.get());
  }

  @Test
  void editsTheProcessOnce() {
    ProcessSummary created = existingProcess();
    EditProcess edit = new EditProcess(grants, definitions, CLOCK, receipts);
    EditProcess.Command command = new EditProcess.Command(WS, created.id(),
        null, "Nova descrição", created.definition().revision(), sameKey());
    AtomicReference<ProcessSummary> winner = new AtomicReference<>();
    race.winner(() -> winner.set(await(edit.execute(command))));

    ProcessSummary answered = await(edit.execute(command));

    assertEquals(winner.get(), answered);
    assertEquals(winner.get(), definitions.get(WS, created.id()));
    assertEquals(1, replays.get());
  }

  @Test
  void savesOneDraftAndDropsTheDocumentOfTheAttemptThatLost() {
    ProcessSummary created = existingProcess();
    SaveDraft.Command command = newDraft(created);
    AtomicReference<StoredDraft> winner = new AtomicReference<>();
    race.winner(() -> winner.set(await(saveDraft().execute(command))));

    StoredDraft answered = await(saveDraft().execute(command));

    assertEquals(winner.get().revision(), answered.revision());
    assertEquals(2, await(definitions.revisions(WS, created.id())).size());
    assertEquals(2, drafts.size());
    assertNotNull(drafts.get(WS, created.id(), answered.revision().id()));
    assertEquals(1, replays.get());
  }

  @Test
  void createsOneConnectionAndDropsTheSecretOfTheAttemptThatLost() {
    CreateConnection.Command command = newConnection(sameKey());
    AtomicReference<Connection> winner = new AtomicReference<>();
    race.winner(() -> winner.set(await(createConnection().execute(command))));

    Connection answered = await(createConnection().execute(command));

    assertEquals(winner.get(), answered);
    assertEquals(1, connections.size());
    assertEquals(1, secrets.size());
    assertEquals(Optional.of(TOKEN), secrets.valueOf(WS, answered.id()));
    assertEquals(1, replays.get());
  }

  @Test
  void createsOnePartner() {
    CreatePartner create = new CreatePartner(grants, partners, CLOCK,
        () -> new PartnerId("n-" + ids.incrementAndGet()), receipts);
    CreatePartner.Command command = new CreatePartner.Command(WS, "entity",
        "Acme", null, PartnerExtensions.none(), sameKey());
    AtomicReference<Partner> winner = new AtomicReference<>();
    race.winner(() -> winner.set(await(create.execute(command))));

    Partner answered = await(create.execute(command));

    assertEquals(winner.get(), answered);
    assertEquals(1, partners.size());
    assertEquals(1, replays.get());
  }

  @Test
  void duplicatesOnceAndDropsTheDocumentOfTheAttemptThatLost() {
    ProcessSummary source = existingProcess();
    DuplicateProcess.Command command = new DuplicateProcess.Command(WS,
        source.id(), sameKey());
    AtomicReference<ProcessSummary> winner = new AtomicReference<>();
    race.winner(() -> winner.set(await(duplicateProcess().execute(command))));

    ProcessSummary answered = await(duplicateProcess().execute(command));

    assertEquals(winner.get(), answered);
    assertEquals(2,
        await(definitions.list(WS, false, null)).items().size());
    assertEquals(2, drafts.size());
    assertNotNull(drafts.get(WS, answered.id(), answered.draftRevision().id()));
    assertEquals(1, replays.get());
  }

  @Test
  void deactivatesOnceAndAnswersBothAttempts() {
    ProcessSummary created = existingProcess();
    await(publishVersion().execute(new PublishVersion.Command(WS, created.id(),
        created.draftRevision().id(), Scenario.key())));
    DeactivateVersion deactivate = new DeactivateVersion(grants, definitions,
        versions, receipts);
    DeactivateVersion.Command command = new DeactivateVersion.Command(WS,
        created.id(), 1, sameKey());
    race.winner(() -> await(deactivate.execute(command)));

    await(deactivate.execute(command));

    assertFalse(await(versions.find(WS, created.id(), 1)).version()
        .isActive());
    assertEquals(1, replays.get());
  }

  @Test
  void keepsTheDocumentWhenTheOutcomeOfTheCreationIsUnknown() {
    IllegalStateException unknown = race.failBeforeWriting(timeout());
    Uni<ProcessSummary> pending = createProcess()
        .execute(newProcess(sameKey()));

    assertSame(unknown,
        assertThrows(IllegalStateException.class, () -> await(pending)));

    assertEquals(1, drafts.size());
  }

  @Test
  void answersTheCreationThatWasWrittenBeforeTheFailure() {
    race.failAfterWriting(timeout());

    ProcessSummary answered = await(
        createProcess().execute(newProcess(sameKey())));

    assertEquals(answered, definitions.get(WS, answered.id()));
    assertNotNull(drafts.get(WS, answered.id(), answered.draftRevision().id()));
    assertEquals(1, drafts.size());
  }

  @Test
  void keepsTheDocumentWhenTheOutcomeOfTheDraftIsUnknown() {
    ProcessSummary created = existingProcess();
    race.failBeforeWriting(timeout());
    Uni<StoredDraft> pending = saveDraft().execute(newDraft(created));

    assertThrows(IllegalStateException.class, () -> await(pending));

    assertEquals(2, drafts.size());
  }

  @Test
  void keepsTheDocumentWhenTheOutcomeOfTheDuplicationIsUnknown() {
    ProcessSummary source = existingProcess();
    race.failBeforeWriting(timeout());
    Uni<ProcessSummary> pending = duplicateProcess().execute(
        new DuplicateProcess.Command(WS, source.id(), sameKey()));

    assertThrows(IllegalStateException.class, () -> await(pending));

    assertEquals(2, drafts.size());
  }

  @Test
  void keepsTheSecretWhenTheOutcomeOfTheConnectionIsUnknown() {
    race.failBeforeWriting(timeout());
    Uni<Connection> pending = createConnection()
        .execute(newConnection(sameKey()));

    assertThrows(IllegalStateException.class, () -> await(pending));

    assertEquals(1, secrets.size());
  }

  @Test
  void keepsTheNewSecretWhenTheOutcomeOfTheChangeIsUnknown() {
    Connection read = connectionWithoutSecret();
    race.failBeforeWriting(timeout());
    Uni<Connection> pending = changeConnection().execute(addSecret(read));

    assertThrows(IllegalStateException.class, () -> await(pending));

    assertEquals(Optional.of(TOKEN), secrets.valueOf(WS, read.id()));
  }

  /**
   * NOTE: o outro pedido igual ainda está gravando; o nome no cofre é o mesmo
   * dos dois.
   */
  @Test
  void keepsTheNewSecretWhileTheSameChangeIsStillBeingWritten() {
    Connection read = connectionWithoutSecret();
    race.failBeforeWriting(ProcessError.conflict("em andamento"));

    assertEquals(ProcessError.Code.CONFLICT,
        failureOf(changeConnection().execute(addSecret(read))));

    assertEquals(Optional.of(TOKEN), secrets.valueOf(WS, read.id()));
  }

  @Test
  void keepsTheSecretOfTheChangeThatWonWhenThisOneLosesTheDispute() {
    Connection read = connectionWithoutSecret();
    race.winner(() -> await(changeConnection().execute(
        new ChangeConnection.Command(WS, read.id(), null,
            new ConnectionChanges(null, null, null, null, "Authorization",
                null, null, ConnectionSecret.of(TOKEN), false),
            read.revision(), Scenario.key()))));
    Uni<Connection> lost = changeConnection().execute(addSecret(read));

    assertEquals(ProcessError.Code.PRECONDITION_FAILED, failureOf(lost));
    assertEquals(Optional.of(TOKEN), secrets.valueOf(WS, read.id()));
  }

  private static IllegalStateException timeout() {
    return new IllegalStateException("prazo estourado");
  }

  private CommandKey sameKey() {
    return new CommandKey(new IdempotencyKey("k-race"), "hash", "hash-path",
        replays::incrementAndGet);
  }

  private CreateProcess createProcess() {
    return new CreateProcess(grants, definitions, drafts, CLOCK,
        () -> new ProcessId("p-" + ids.incrementAndGet()),
        this::nextRevision, receipts);
  }

  private static CreateProcess.Command newProcess(CommandKey key) {
    return new CreateProcess.Command(WS, "Admissão", null,
        document(Graphs.valid()), key);
  }

  private ProcessSummary existingProcess() {
    return await(createProcess().execute(newProcess(Scenario.key())));
  }

  private DraftRevisionId nextRevision() {
    return new DraftRevisionId("r-" + ids.incrementAndGet());
  }

  private SaveDraft saveDraft() {
    return new SaveDraft(grants, definitions, drafts, CLOCK,
        this::nextRevision, receipts);
  }

  private SaveDraft.Command newDraft(ProcessSummary read) {
    return new SaveDraft.Command(WS, read.id(), read.draftRevision().id(),
        document(Graphs.renamed("Outra")), sameKey());
  }

  private DuplicateProcess duplicateProcess() {
    return new DuplicateProcess(grants, definitions, drafts, receipts, CLOCK,
        () -> new ProcessId("p-" + ids.incrementAndGet()), this::nextRevision);
  }

  private PublishVersion publishVersion() {
    GraphCheck check = new GraphCheck(
        new GraphValidator(new NoExpressions(), TestActivities.catalog()),
        connections,
        graph -> VersionConnections.of(graph, TestActivities.catalog()),
        partners);
    return new PublishVersion(grants, definitions, drafts, versions, receipts,
        check, CLOCK);
  }

  private CreateConnection createConnection() {
    return new CreateConnection(grants, connections, secrets, CLOCK,
        () -> new ConnectionId("c-" + ids.incrementAndGet()),
        DestinationPolicy.STRICT, receipts);
  }

  private static CreateConnection.Command newConnection(CommandKey key) {
    return new CreateConnection.Command(WS, "Pedidos", "http", API, null, null,
        "Authorization", null, null, ConnectionSecret.of(TOKEN), key);
  }

  private Connection connectionWithoutSecret() {
    return await(createConnection().execute(new CreateConnection.Command(WS,
        "Pedidos", "http", API, null, null, null, null, null, null,
        Scenario.key())));
  }

  private ChangeConnection changeConnection() {
    return new ChangeConnection(grants, connections, secrets, CLOCK,
        DestinationPolicy.STRICT, receipts);
  }

  private ChangeConnection.Command addSecret(Connection read) {
    return new ChangeConnection.Command(WS, read.id(), null,
        new ConnectionChanges(null, null, null, null, "Authorization", null,
            null, ConnectionSecret.of(TOKEN), false),
        read.revision(), sameKey());
  }

  /**
   * NOTE: os fakes do núcleo aceitam a segunda gravação da mesma chave; aqui a
   * gravação segue o contrato das portas: com o recibo já escrito, ela falha
   * com {@code conflict}, e a duplicação devolve a cópia de quem gravou.
   */
  private static final class Race {

    private final InMemoryReceipts receipts;
    private Runnable winner;
    private RuntimeException failureBeforeWriting;
    private RuntimeException failureAfterWriting;

    Race(InMemoryReceipts receipts) {
      this.receipts = receipts;
    }

    void winner(Runnable attempt) {
      winner = attempt;
    }

    <T extends RuntimeException> T failBeforeWriting(T failure) {
      failureBeforeWriting = failure;
      return failure;
    }

    void failAfterWriting(RuntimeException failure) {
      failureAfterWriting = failure;
    }

    <T> Uni<T> write(WorkspaceId workspace, CommandContext context,
        Supplier<Uni<T>> write) {
      return Uni.createFrom().deferred(() -> {
        if (failureBeforeWriting != null) {
          RuntimeException failure = failureBeforeWriting;
          failureBeforeWriting = null;
          return Uni.createFrom().failure(failure);
        }
        if (runWinner() && receipts.has(workspace, context)) {
          return Uni.createFrom()
              .failure(ProcessError.conflict("Este pedido já foi gravado."));
        }
        return failingAfter(write.get());
      });
    }

    boolean runWinner() {
      Runnable attempt = winner;
      winner = null;
      if (attempt == null) {
        return false;
      }
      attempt.run();
      return true;
    }

    private <T> Uni<T> failingAfter(Uni<T> written) {
      RuntimeException failure = failureAfterWriting;
      failureAfterWriting = null;
      if (failure == null) {
        return written;
      }
      return written.flatMap(done -> Uni.createFrom().failure(failure));
    }
  }

  private static final class RacingDefinitions extends InMemoryDefinitions {

    private final InMemoryReceipts receipts;
    private final Race race;

    RacingDefinitions(InMemoryReceipts receipts, Race race) {
      super(receipts);
      this.receipts = receipts;
      this.race = race;
    }

    @Override
    public Uni<ProcessSummary> create(ProcessSummary created,
        CommandContext context) {
      return race.write(created.workspace(), context,
          () -> super.create(created, context));
    }

    @Override
    public Uni<ProcessSummary> save(ProcessSummary read,
        ProcessDefinition changed, Instant at, CommandContext context) {
      return race.write(read.workspace(), context,
          () -> super.save(read, changed, at, context));
    }

    @Override
    public Uni<ProcessSummary> saveDraft(ProcessSummary read,
        ProcessDefinition.DraftSaved saved, CommandContext context) {
      return race.write(read.workspace(), context,
          () -> super.saveDraft(read, saved, context));
    }

    @Override
    public Uni<ProcessSummary> duplicate(ProcessSummary copy,
        CommandContext context) {
      return Uni.createFrom().deferred(() -> {
        if (race.runWinner()) {
          return Uni.createFrom().item(receipts
              .stored(copy.workspace(), context.actor(), context.key())
              .result(ProcessSummary.class));
        }
        return race.write(copy.workspace(), context,
            () -> super.duplicate(copy, context));
      });
    }
  }

  private static final class RacingConnections extends InMemoryConnections {

    private final Race race;

    RacingConnections(Race race) {
      this.race = race;
    }

    @Override
    public Uni<Void> add(Connection connection, CommandContext context) {
      return race.write(connection.workspace(), context,
          () -> super.add(connection, context));
    }

    @Override
    public Uni<Void> replace(Connection read, Connection changed,
        CommandContext context) {
      return race.write(read.workspace(), context,
          () -> super.replace(read, changed, context));
    }
  }

  private static final class RacingPartners extends InMemoryPartners {

    private final Race race;

    RacingPartners(Race race) {
      this.race = race;
    }

    @Override
    public Uni<Void> add(Partner partner, CommandContext context) {
      return race.write(partner.workspace(), context,
          () -> super.add(partner, context));
    }
  }

  private static final class RacingVersions extends InMemoryVersions {

    private final Race race;

    RacingVersions(InMemoryDefinitions definitions,
        InMemoryDraftDocuments documents, InMemoryReceipts receipts,
        InMemoryConnections connections, InMemoryPartners partners,
        Race race) {
      super(definitions, documents, receipts, connections, partners);
      this.race = race;
    }

    @Override
    public Uni<Void> deactivate(WorkspaceId workspace, ProcessId id,
        int number, CommandContext context) {
      return race.write(workspace, context,
          () -> super.deactivate(workspace, id, number, context));
    }
  }
}
