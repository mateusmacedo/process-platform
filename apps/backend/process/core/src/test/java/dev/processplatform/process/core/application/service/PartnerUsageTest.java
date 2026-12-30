package dev.processplatform.process.core.application.service;

import static dev.processplatform.process.core.application.service.Scenario.CLOCK;
import static dev.processplatform.process.core.application.service.Scenario.WS;
import static dev.processplatform.process.core.application.service.Scenario.assertFails;
import static dev.processplatform.process.core.application.service.Scenario.await;
import static dev.processplatform.process.core.application.service.Scenario.failureOf;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.core.ProcessError;
import dev.processplatform.process.core.domain.model.Partner;
import dev.processplatform.process.core.domain.model.PartnerExtensions;
import dev.processplatform.process.core.domain.model.PartnerId;
import dev.processplatform.process.core.domain.model.PartnerUsage;
import dev.processplatform.process.core.domain.model.PartnerUse;
import dev.processplatform.process.core.domain.model.ProcessId;
import dev.processplatform.process.core.domain.model.ProcessSummary;
import dev.processplatform.process.core.domain.model.TestCollaborations;
import dev.processplatform.process.core.domain.model.ValidationIssue;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Participant;
import io.smallrye.mutiny.Uni;

/** O índice de uso dos parceiros que a publicação grava, e a leitura dele. */
class PartnerUsageTest {

  private final Scenario scenario = new Scenario();

  private Partner partner(String id, String type) {
    return await(new CreatePartner(scenario.grants, scenario.partners, CLOCK,
        () -> new PartnerId(id), scenario.receipts).execute(
            new CreatePartner.Command(WS, type, id, null,
                PartnerExtensions.none(), Scenario.key())));
  }

  private static Graph citing(List<String> companies, List<String> roles) {
    return TestCollaborations.declaring(Graphs.valid(),
        List.of(TestCollaborations.store(), TestCollaborations.supplier()
            .withPartners(companies, roles)));
  }

  private ProcessSummary published(String name, Graph graph) {
    ProcessSummary created = scenario.create(name, graph);
    await(scenario.publishVersion().execute(publication(created)));
    return created;
  }

  private static PublishVersion.Command publication(ProcessSummary summary) {
    return new PublishVersion.Command(WS, summary.id(),
        summary.draftRevision().id(),
        Scenario.key("k-" + summary.id().value(), "hash"));
  }

  private ViewPartner.Result view(Partner partner) {
    return await(new ViewPartner(scenario.grants, scenario.partners,
        scenario.definitions)
        .execute(new ViewPartner.Command(WS, partner.id())));
  }

  private ProcessError refusalToRemove(Partner partner) {
    RemovePartner remove = new RemovePartner(scenario.grants,
        scenario.partners, scenario.definitions, scenario.receipts);
    RemovePartner.Command command = new RemovePartner.Command(WS,
        partner.id(), partner.revision(), Scenario.key());
    return assertFails(remove.execute(command));
  }

  @Test
  void aPublishedVersionUsesTheCompaniesAndTheRolesItCites() {
    Partner acme = partner("pe-acme", "entity");
    Partner supplier = partner("pr-fornecedor", "role");
    Partner unused = partner("pe-livre", "entity");
    ProcessSummary buying = published("Comprar",
        citing(List.of("pe-acme"), List.of("pr-fornecedor")));

    List<PartnerUsage> expected = List
        .of(new PartnerUsage(buying.id(), "Comprar", List.of(1)));
    assertEquals(expected, view(acme).usedBy());
    assertEquals(expected, view(supplier).usedBy());
    assertEquals(List.of(), view(unused).usedBy());
    assertEquals(acme, view(acme).partner());
  }

  @Test
  void joinsTheVersionsByProcessInTheOrderOfTheNames() {
    Partner acme = partner("pe-acme", "entity");
    ProcessSummary selling = scenario.create("Vender");
    ProcessSummary buying = scenario.create("Comprar");
    scenario.partners.markUsed(Set.of(acme.id()),
        new PartnerUse(selling.id(), 2));
    scenario.partners.markUsed(Set.of(acme.id()),
        new PartnerUse(selling.id(), 1));
    scenario.partners.markUsed(Set.of(acme.id()),
        new PartnerUse(buying.id(), 4));

    assertEquals(
        List.of(new PartnerUsage(buying.id(), "Comprar", List.of(4)),
            new PartnerUsage(selling.id(), "Vender", List.of(1, 2))),
        view(acme).usedBy());
  }

  @Test
  void theProcessThatIsNotFoundAppearsByItsId() {
    Partner acme = partner("pe-acme", "entity");
    ProcessId gone = new ProcessId("p-sumiu");
    scenario.partners.markUsed(Set.of(acme.id()), new PartnerUse(gone, 1));

    assertEquals(List.of(new PartnerUsage(gone, "p-sumiu", List.of(1))),
        view(acme).usedBy());
  }

  @Test
  void refusesToRemoveThePartnerInUseAndSaysTheProcesses() {
    Partner acme = partner("pe-acme", "entity");
    published("Vender", citing(List.of("pe-acme"), List.of()));
    published("Comprar", citing(List.of("pe-acme"), List.of()));

    ProcessError refused = refusalToRemove(acme);

    assertEquals(ProcessError.Code.PARTNER_IN_USE, refused.code());
    assertEquals("O parceiro não pode sair, porque versões publicadas o usam."
        + " Processos: \"Comprar\", \"Vender\".", refused.getMessage());
    assertEquals(acme, scenario.partners.get(WS, acme.id()));
  }

  /** A publicação entra depois da leitura e antes da remoção. */
  @Test
  void refusesThePartnerThatCameIntoUseWhileItWasBeingRemoved() {
    ProcessId buying = scenario.create("Comprar").id();
    InMemoryPartners disputed = new InMemoryPartners() {
      @Override
      public Uni<Void> remove(Partner read) {
        markUsed(Set.of(read.id()), new PartnerUse(buying, 1));
        return super.remove(read);
      }
    };
    Partner acme = await(new CreatePartner(scenario.grants, disputed, CLOCK,
        () -> new PartnerId("pe-acme"), scenario.receipts).execute(
            new CreatePartner.Command(WS,
                "entity", "Acme", null, PartnerExtensions.none(),
                Scenario.key())));
    Uni<Void> removing = new RemovePartner(scenario.grants, disputed,
        scenario.definitions, scenario.receipts).execute(
            new RemovePartner.Command(WS, acme.id(), acme.revision(),
                Scenario.key()));

    ProcessError refused = assertThrows(ProcessError.class,
        () -> await(removing));

    assertEquals(ProcessError.Code.PARTNER_IN_USE, refused.code());
    assertTrue(refused.getMessage().contains("\"Comprar\""));
    assertEquals(acme, disputed.get(WS, acme.id()));
  }

  @Test
  void namesUpToFiveProcessesInTheRefusal() {
    Partner acme = partner("pe-acme", "entity");
    for (String name : List.of("A", "B", "C", "D", "E", "F", "G")) {
      published(name, citing(List.of("pe-acme"), List.of()));
    }

    assertEquals("O parceiro não pode sair, porque versões publicadas o usam."
        + " Processos: \"A\", \"B\", \"C\", \"D\", \"E\" e mais 2.",
        refusalToRemove(acme).getMessage());
  }

  @Test
  void aDraftThatCitesThePartnerDoesNotHoldIt() {
    Partner acme = partner("pe-acme", "entity");
    scenario.create("Comprar", citing(List.of("pe-acme"), List.of()));

    await(new RemovePartner(scenario.grants, scenario.partners,
        scenario.definitions, scenario.receipts).execute(
            new RemovePartner.Command(WS, acme.id(), acme.revision(),
                Scenario.key())));

    assertNull(scenario.partners.get(WS, acme.id()));
  }

  @Test
  void keepsTheOtherRefusalsOfTheRemoval() {
    Partner acme = partner("pe-acme", "entity");
    RemovePartner remove = new RemovePartner(scenario.grants,
        scenario.partners, scenario.definitions, scenario.receipts);

    assertEquals(ProcessError.Code.PRECONDITION_FAILED,
        failureOf(remove.execute(new RemovePartner.Command(WS, acme.id(),
            acme.revision() + 1, Scenario.key()))));
  }

  @Test
  void refusesToPublishThePartnerThatDoesNotExist() {
    partner("pe-acme", "entity");
    ProcessSummary created = scenario.create("Comprar",
        citing(List.of("pe-acme", "pe-sumiu"), List.of("pe-acme")));

    ProcessError refused = assertFails(
        scenario.publishVersion().execute(publication(created)));

    assertEquals(ProcessError.Code.INVALID_GRAPH, refused.code());
    assertEquals(List.of(
        "partner-unknown:p-fornecedor:partnerEntityRefs:pe-sumiu",
        "partner-unknown:p-fornecedor:partnerRoleRefs:pe-acme"),
        refused.issues().stream().map(ValidationIssue::key).toList());
    assertEquals(0, scenario.definitions.get(WS, created.id()).definition()
        .latestVersion());
  }

  @Test
  void showsWhatIsMissingInTheWorkspaceBeforePublishing() {
    ProcessSummary selling = published("Vender", Graphs.valid());
    Participant seller = TestCollaborations.using("p-vendas",
        selling.id().value(), 1);
    Participant gone = TestCollaborations.using("p-entrega",
        selling.id().value(), 9);
    Participant blank = TestCollaborations.using("p-vazio", " ", 1);
    Graph drawing = TestCollaborations.declaring(Graphs.valid(),
        List.of(TestCollaborations.store(), seller, gone, blank));
    ProcessSummary created = scenario.create("Comprar", drawing);

    ValidateProcess.Result result = await(scenario.validateProcess()
        .execute(new ValidateProcess.Command(WS, created.id(),
            Scenario.document(drawing))));

    assertEquals(List.of("participant-process-unknown:p-entrega",
        "participant-process-unknown:p-vazio"),
        result.issues().stream().map(ValidationIssue::key).toList());
  }
}
