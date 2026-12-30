package dev.processplatform.process.core.application.service;

import static dev.processplatform.process.core.application.service.Scenario.WS;
import static dev.processplatform.process.core.application.service.Scenario.failureOf;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.core.ProcessError;
import dev.processplatform.process.core.domain.model.ContractFile;
import dev.processplatform.process.core.domain.model.DraftRevisionId;
import dev.processplatform.process.core.domain.model.ProcessId;
import dev.processplatform.process.core.domain.model.ProcessPermission;
import dev.processplatform.process.core.domain.model.Revision;
import dev.processplatform.process.graph.domain.model.ItemDeclaration;
import dev.processplatform.process.graph.domain.model.SchemaConversion;
import io.smallrye.mutiny.Uni;

class PermissionsTest {

  private static final ProcessId ID = new ProcessId("p-1");

  private final Scenario scenario = new Scenario();
  private final FakeGrants nobody = new FakeGrants();

  private Map<String, Supplier<Uni<?>>> commands(FakeGrants grants) {
    Map<String, Supplier<Uni<?>>> commands = new LinkedHashMap<>();
    commands.put("list", () -> new ListProcesses(grants, scenario.definitions)
        .execute(new ListProcesses.Command(WS, false, null)));
    commands.put("view", () -> new ViewProcess(grants, scenario.definitions)
        .execute(new ViewProcess.Command(WS, ID)));
    commands.put("create", () -> new CreateProcess(grants,
        scenario.definitions, scenario.drafts, Scenario.CLOCK,
        scenario::nextProcessId, scenario::nextRevisionId, scenario.receipts)
        .execute(new CreateProcess.Command(WS, "Nome", null,
            Scenario.document(Graphs.valid()), Scenario.key())));
    commands.put("edit", () -> new EditProcess(grants, scenario.definitions,
        Scenario.CLOCK, scenario.receipts).execute(
            new EditProcess.Command(WS, ID, "Nome", null, new Revision(1),
                Scenario.key())));
    commands.put("archive", () -> new ArchiveProcess(grants,
        scenario.definitions, Scenario.CLOCK, scenario.receipts)
        .execute(new ArchiveProcess.Command(WS, ID, new Revision(1),
            Scenario.key())));
    commands.put("restore", () -> new RestoreProcess(grants,
        scenario.definitions, Scenario.CLOCK, scenario.receipts)
        .execute(new RestoreProcess.Command(WS, ID, new Revision(1),
            Scenario.key())));
    commands.put("duplicate", () -> new DuplicateProcess(grants,
        scenario.definitions, scenario.drafts, scenario.receipts,
        Scenario.CLOCK, scenario::nextProcessId, scenario::nextRevisionId)
        .execute(new DuplicateProcess.Command(WS, ID,
            Scenario.key("k", "h"))));
    commands.put("readDraft", () -> new ReadDraft(grants,
        scenario.definitions, scenario.drafts)
        .execute(new ReadDraft.Command(WS, ID)));
    commands.put("saveDraft", () -> new SaveDraft(grants,
        scenario.definitions, scenario.drafts, Scenario.CLOCK,
        scenario::nextRevisionId, scenario.receipts)
        .execute(new SaveDraft.Command(WS, ID, new DraftRevisionId("r"),
            Scenario.document(Graphs.valid()), Scenario.key())));
    commands.put("revisions", () -> new ListRevisions(grants,
        scenario.definitions).execute(new ListRevisions.Command(WS, ID)));
    commands.put("nodeTypes", () -> new ListNodeTypes(grants)
        .execute(new ListNodeTypes.Command(WS)));
    commands.put("convertSchema", () -> new ConvertSchema(grants,
        schema -> new SchemaConversion(
            new ItemDeclaration.Structure(List.of()), false, null, List.of()))
        .execute(new ConvertSchema.Command(WS, "{}")));
    commands.put("readContract", () -> new ReadContract(grants,
        scenario.definitions, new FakeContracts())
        .execute(new ReadContract.Command(WS, ID, new ContractFile("c.json",
            "{}", ContractFile.Kind.CONTRACT), Set.of())));
    commands.put("validate", () -> new ValidateProcess(grants,
        scenario.definitions, scenario.versions, scenario.check())
        .execute(new ValidateProcess.Command(WS, ID,
            Scenario.document(Graphs.valid()))));
    commands.put("compare", () -> new CompareRevisions(grants,
        scenario.definitions, scenario.drafts, scenario.versions)
        .execute(new CompareRevisions.Command(WS, ID, "draft", "draft")));
    commands.put("publish", () -> new PublishVersion(grants,
        scenario.definitions, scenario.drafts, scenario.versions,
        scenario.receipts, scenario.check(), Scenario.CLOCK)
        .execute(new PublishVersion.Command(WS, ID,
            new DraftRevisionId("r"), Scenario.key("k", "h"))));
    commands.put("versions", () -> new ListVersions(grants,
        scenario.definitions, scenario.versions)
        .execute(new ListVersions.Command(WS, ID)));
    commands.put("version", () -> new ReadVersion(grants,
        scenario.definitions, scenario.versions)
        .execute(new ReadVersion.Command(WS, ID, 1)));
    commands.put("deactivate", () -> new DeactivateVersion(grants,
        scenario.definitions, scenario.versions, scenario.receipts)
        .execute(new DeactivateVersion.Command(WS, ID, 1, Scenario.key())));
    return commands;
  }

  @Test
  void refusesEveryCommandToAPersonWithoutPermissions() {
    commands(nobody).forEach((name, command) -> assertEquals(
        ProcessError.Code.FORBIDDEN, failureOf(command.get()), name));
  }

  @Test
  void refusesToPublishToAPersonWhoCanOnlyReadAndUpdate() {
    FakeGrants editor = new FakeGrants().allow(WS, ProcessPermission.READ,
        ProcessPermission.UPDATE);

    Map<String, Supplier<Uni<?>>> commands = commands(editor);

    for (String name : new String[]{"publish", "deactivate", "create",
        "duplicate"}) {
      assertEquals(ProcessError.Code.FORBIDDEN,
          failureOf(commands.get(name).get()), name);
    }
  }
}
