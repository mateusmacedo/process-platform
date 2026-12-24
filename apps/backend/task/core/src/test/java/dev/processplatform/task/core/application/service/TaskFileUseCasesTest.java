package dev.processplatform.task.core.application.service;

import static dev.processplatform.task.core.TaskSamples.BRUNO;
import static dev.processplatform.task.core.TaskSamples.CLOCK;
import static dev.processplatform.task.core.TaskSamples.EXPRESSIONS;
import static dev.processplatform.task.core.TaskSamples.NOW;
import static dev.processplatform.task.core.TaskSamples.TASK;
import static dev.processplatform.task.core.TaskSamples.WORKSPACE;
import static dev.processplatform.task.core.TaskSamples.assertFails;
import static dev.processplatform.task.core.TaskSamples.await;
import static dev.processplatform.task.core.TaskSamples.bySystem;
import static dev.processplatform.task.core.TaskSamples.complete;
import static dev.processplatform.task.core.TaskSamples.contractForm;
import static dev.processplatform.task.core.TaskSamples.openTask;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.FileRules;
import dev.processplatform.task.core.TaskError;
import dev.processplatform.task.core.TaskError.Code;
import dev.processplatform.task.core.domain.model.CommandRequest;
import dev.processplatform.task.core.domain.model.FileContent;
import dev.processplatform.task.core.domain.model.FileLocation;
import dev.processplatform.task.core.domain.model.HumanTask;
import dev.processplatform.task.core.domain.model.IdempotencyKey;
import dev.processplatform.task.core.domain.model.TaskAssignee;
import dev.processplatform.task.core.domain.model.TaskCandidates;
import dev.processplatform.task.core.domain.model.TaskFile;
import dev.processplatform.task.core.domain.model.TaskForm.FieldType;
import dev.processplatform.task.core.domain.model.TaskForm.FormField;
import dev.processplatform.task.core.domain.model.TaskPermission;

class TaskFileUseCasesTest {

  private static final byte[] CONTENT = {1, 2, 3};

  private final FakeGrants grants = new FakeGrants();
  private final InMemoryTasks tasks = new InMemoryTasks();
  private final FakePeople people = new FakePeople();
  private final FakeTaskFiles files = new FakeTaskFiles();
  private final FakeTaskFileContents contents = new FakeTaskFileContents();
  private final SendTaskFile send = new SendTaskFile(grants, people, tasks,
      files, contents, CLOCK);
  private final DecideTask decide = new DecideTask(grants, people, tasks,
      new DecisionFiles(files, contents), CLOCK, EXPRESSIONS,
      new FieldChecks(new FakeFieldChecker(), FieldChecks.DEADLINE));
  private final DownloadTaskFile download = new DownloadTaskFile(grants,
      people, tasks, contents);

  @BeforeEach
  void storeTheTaskAndAllowTheWork() {
    tasks.put(WORKSPACE, openTask(contractForm()));
    grants.allow(WORKSPACE, TaskPermission.COMPLETE, TaskPermission.READ);
  }

  private static CommandRequest request(String key, String hash) {
    return new CommandRequest(new IdempotencyKey(key), hash, "corr-1");
  }

  private static SendTaskFile.Command sending(String field, String name,
      byte[] content, String key) {
    return new SendTaskFile.Command(new TaskTarget(WORKSPACE, TASK), field,
        name, new FileContent(content),
        request(key, field + name + content.length));
  }

  private TaskFile sent(String field, String name, String key) {
    return await(send.execute(sending(field, name, CONTENT, key)));
  }

  private HumanTask decided(Map<String, Object> values, String key) {
    return await(decide.execute(new DecideTask.Command(
        new TaskTarget(WORKSPACE, TASK), complete(values),
        request(key, "hash-" + key))));
  }

  private static Map<String, Object> values(Object contract, Object extra) {
    Map<String, Object> values = new LinkedHashMap<>();
    values.put("f-contract", contract);
    values.put("f-extra", extra);
    return values;
  }

  private TaskError refusal(Map<String, Object> values) {
    TaskError error = assertThrows(TaskError.class,
        () -> decided(values, "k-decide"));
    assertEquals(Code.INVALID_INPUT, error.code());
    return error;
  }

  @Test
  void keepsTheFileAsPendingWithItsTypeFromTheExtension() {
    TaskFile file = sent("f-contract", "Contrato.PDF", "k-1");

    assertEquals("application/pdf", file.mediaType());
    assertEquals(3, file.size());
    assertEquals(NOW.plus(Duration.ofDays(7)), file.expiresAt());
    assertEquals(Boolean.FALSE, contents.isKept(file.id()));
  }

  @Test
  void repeatingTheKeyReturnsTheSameFile() {
    TaskFile first = sent("f-contract", "a.pdf", "k-1");
    TaskFile again = sent("f-contract", "a.pdf", "k-1");

    assertEquals(first, again);
    assertEquals(1, files.all().size());
  }

  @Test
  void repeatingASendThatPassedTheCheckKeepsTheDecidedFileKept() {
    TaskFile used = sent("f-contract", "a.pdf", "k-1");
    HumanTask open = tasks.get(WORKSPACE, TASK);
    decided(values(used.id(), null), "k-decide");
    tasks.put(WORKSPACE, open);

    sent("f-contract", "a.pdf", "k-1");

    assertEquals(Boolean.TRUE, contents.isKept(used.id()));
  }

  @Test
  void theSameKeyWithAnotherRequestIsRefused() {
    sent("f-contract", "a.pdf", "k-1");

    assertFails(Code.IDEMPOTENCY_KEY_REUSED,
        send.execute(sending("f-contract", "b.pdf", CONTENT, "k-1")));
    assertEquals(1, contents.size());
  }

  @Test
  void aConcurrentRequestOfTheSameKeyWinsTheRecord() {
    TaskFile winner = sent("f-contract", "a.pdf", "k-1");
    FakeTaskFiles late = new FakeTaskFiles();
    late.interfere(() -> late.put(winner));

    TaskFile file = await(new SendTaskFile(grants, people, tasks, late,
        contents, CLOCK).execute(
            sending("f-contract", "a.pdf", CONTENT, "k-1")));

    assertEquals(winner, file);
  }

  @Test
  void refusesWhatTheFieldDoesNotAccept() {
    assertFails(Code.INVALID_INPUT,
        send.execute(sending("f-has", "a.pdf", CONTENT, "k-1")));
    assertFails(Code.INVALID_INPUT,
        send.execute(sending("f-contract", " ", CONTENT, "k-2")));
    assertFails(Code.INVALID_INPUT, send.execute(
        sending("f-contract", "a".repeat(252) + ".pdf", CONTENT, "k-3")));
    assertFails(Code.INVALID_INPUT,
        send.execute(sending("f-contract", null, CONTENT, "k-4")));
    assertFails(Code.INVALID_INPUT,
        send.execute(sending("f-contract", "a.pdf", new byte[0], "k-5")));
    assertFails(Code.FILE_TYPE_NOT_ACCEPTED,
        send.execute(sending("f-contract", "a.exe", CONTENT, "k-6")));
    assertFails(Code.FILE_TOO_LARGE, send
        .execute(sending("f-contract", "a.pdf", new byte[1_001], "k-7")));
    assertEquals(0, files.all().size());
  }

  @Test
  void refusesANameWithAControlCharacter() {
    assertFails(Code.INVALID_INPUT, send.execute(
        sending("f-contract", "a.pdf\nb.pdf", CONTENT, "k-1")));
    assertEquals(0, contents.size());
  }

  @Test
  void onlyWhoCanDecideTheTaskSendsAFile() {
    grants.allow(WORKSPACE, TaskPermission.READ);
    assertFails(Code.FORBIDDEN,
        send.execute(sending("f-contract", "a.pdf", CONTENT, "k-1")));

    grants.allow(WORKSPACE, TaskPermission.COMPLETE);
    tasks.put(WORKSPACE, openTask(contractForm()).block(3, bySystem("e"))
        .state());
    assertFails(Code.RUN_PAUSED,
        send.execute(sending("f-contract", "a.pdf", CONTENT, "k-2")));
  }

  @Test
  void acceptsAtMostFiftyFiles() {
    for (int index = 0; index < 50; index++) {
      sent("f-contract", "a.pdf", "k-" + index);
    }

    assertFails(Code.TOO_MANY_FILES,
        send.execute(sending("f-contract", "a.pdf", CONTENT, "k-last")));
  }

  @Test
  void decidesWithTheReferenceAndKeepsOnlyWhatIsUsed() {
    TaskFile used = sent("f-contract", "a.pdf", "k-1");
    TaskFile replaced = sent("f-contract", "b.pdf", "k-2");

    HumanTask task = decided(values(used.id(), null), "k-decide");

    assertEquals(used.reference().toValue(), task.decided().orElseThrow()
        .decision().values().get("f-contract"));
    assertEquals(Boolean.TRUE, contents.isKept(used.id()));
    assertEquals(Boolean.FALSE, contents.isKept(replaced.id()));
  }

  @Test
  void refusesAFileThatIsNotOfTheFieldOrOfTheTaskOrTooOld() {
    TaskFile extra = sent("f-extra", "a.pdf", "k-1");
    TaskFile old = sent("f-contract", "b.pdf", "k-2");
    files.put(new TaskFile(
        new FileLocation(WORKSPACE, TASK, "expired"), "f-contract", "c.pdf",
        "application/pdf", 1, FakeGrants.ANA, "h", NOW));

    for (Object contract : new Object[]{extra.id(), "expired", "unknown",
        7}) {
      assertEquals("O arquivo do campo Contrato não está mais disponível."
          + " Envie de novo.", refusal(values(contract, null)).getMessage());
    }
    assertEquals(Boolean.FALSE, contents.isKept(old.id()));
  }

  @Test
  void aHiddenFileFieldIsDroppedWithoutRefusing() {
    TaskFile used = sent("f-contract", "a.pdf", "k-1");

    HumanTask task = decided(values(used.id(), "unknown"), "k-decide");

    assertNull(task.decided().orElseThrow().decision().values()
        .get("f-extra"));
  }

  @Test
  void releasesNothingWhenTheTransactionFails() {
    TaskFile used = sent("f-contract", "a.pdf", "k-1");
    tasks.interfere(() -> {
      throw new IllegalStateException("fora do ar");
    });

    Map<String, Object> chosen = values(used.id(), null);
    assertThrows(IllegalStateException.class,
        () -> decided(chosen, "k-decide"));
    assertEquals(Boolean.TRUE, contents.isKept(used.id()));
  }

  @Test
  void doesNotReleaseTheFileOfTheDecisionThatWon() {
    TaskFile mine = sent("f-contract", "a.pdf", "k-1");
    TaskFile theirs = sent("f-contract", "b.pdf", "k-2");
    HumanTask original = tasks.get(WORKSPACE, TASK);
    decided(values(theirs.id(), null), "k-first");
    tasks.put(WORKSPACE, original);
    tasks.interfere(() -> {
      throw new IllegalStateException("fora do ar");
    });

    Map<String, Object> chosen = values(mine.id(), null);
    assertThrows(IllegalStateException.class,
        () -> decided(chosen, "k-second"));

    assertEquals(Boolean.TRUE, contents.isKept(theirs.id()));
  }

  @Test
  void aFailureToReleaseDoesNotStopTheDecision() {
    TaskFile used = sent("f-contract", "a.pdf", "k-1");
    sent("f-contract", "b.pdf", "k-2");
    contents.failReleasing(new IllegalStateException("sem objeto"));

    decided(values(used.id(), null), "k-decide");

    assertEquals(Boolean.TRUE, contents.isKept(used.id()));
  }

  @Test
  void downloadsTheFileOfTheDecision() {
    TaskFile used = sent("f-contract", "a.pdf", "k-1");
    TaskFile pending = sent("f-contract", "b.pdf", "k-2");
    TaskTarget target = new TaskTarget(WORKSPACE, TASK);
    assertFails(Code.NOT_FOUND, download.execute(target, used.id()));
    decided(values(used.id(), null), "k-decide");

    DownloadTaskFile.Download file = await(
        download.execute(target, used.id()));

    assertEquals("a.pdf", file.name());
    assertEquals(new FileContent(CONTENT), file.content());
    assertFails(Code.NOT_FOUND, download.execute(target, pending.id()));
  }

  @Test
  void downloadAsksForTheTaskOrTheRunPermission() {
    TaskFile used = sent("f-contract", "a.pdf", "k-1");
    decided(values(used.id(), null), "k-decide");
    TaskTarget target = new TaskTarget(WORKSPACE, TASK);
    grants.actAs(BRUNO);

    grants.allow(WORKSPACE, TaskPermission.COMPLETE);
    assertFails(Code.FORBIDDEN, download.execute(target, used.id()));

    grants.allow(WORKSPACE, TaskPermission.EXECUTIONS_READ);
    assertTrue(await(download.execute(target, used.id())).content().size() > 0);
  }

  @Test
  void theTaskPermissionOnlyDownloadsWhatThePersonSees() {
    tasks.put(WORKSPACE, openTask(contractForm())
        .reassign(TaskCandidates.of(TaskAssignee.person(FakeGrants.ANA)),
            bySystem("r"))
        .state());
    TaskFile used = sent("f-contract", "a.pdf", "k-1");
    decided(values(used.id(), null), "k-decide");
    grants.actAs(BRUNO);
    grants.allow(WORKSPACE, TaskPermission.READ);

    assertFails(Code.NOT_FOUND,
        download.execute(new TaskTarget(WORKSPACE, TASK), used.id()));
  }

  @Test
  void onlyAFileFieldDeclaresFileRulesAndTheyHaveToBeValid() {
    for (FileRules rules : new FileRules[]{null,
        new FileRules(List.of(), 1), new FileRules(List.of("pdf"), 0)}) {
      Optional<FileRules> refused = Optional.ofNullable(rules);
      assertThrows(IllegalArgumentException.class,
          () -> field(FieldType.FILE, refused));
    }
    Optional<FileRules> valid = Optional
        .of(new FileRules(List.of("pdf"), 1));
    assertThrows(IllegalArgumentException.class,
        () -> field(FieldType.TEXT, valid));
  }

  private static FormField field(FieldType type, Optional<FileRules> rules) {
    return new FormField("f", "F", type, false, List.of(), Optional.empty(),
        Optional.empty(), Optional.empty(), List.of(), rules);
  }
}
