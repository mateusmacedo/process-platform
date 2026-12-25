package dev.processplatform.process.core.domain.model;

import static dev.processplatform.process.core.domain.model.TestCollaborations.at;
import static dev.processplatform.process.core.domain.model.TestCollaborations.declaring;
import static dev.processplatform.process.core.domain.model.TestCollaborations.flow;
import static dev.processplatform.process.core.domain.model.TestCollaborations.partner;
import static dev.processplatform.process.core.domain.model.TestCollaborations.pool;
import static dev.processplatform.process.core.domain.model.TestCollaborations.store;
import static dev.processplatform.process.core.domain.model.TestCollaborations.supplier;
import static dev.processplatform.process.core.domain.model.TestCollaborations.using;
import static dev.processplatform.process.core.domain.model.TestIssues.issue;
import static dev.processplatform.process.core.domain.model.TestIssues.keys;
import static dev.processplatform.process.graph.domain.model.TestGraphs.around;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.Collaboration;
import dev.processplatform.process.graph.domain.model.ErrorDeclaration;
import dev.processplatform.process.graph.domain.model.Declarations;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.Participant;
import dev.processplatform.process.graph.domain.model.PublishedGraphs;
import dev.processplatform.process.graph.domain.model.VersionRef;

class CollaborationRulesTest {

  private static final Graph PROCESS = around(node("t", NodeKind.TASK));

  private static List<ValidationIssue> of(CollaborationReferences references,
      Participant... participants) {
    return CollaborationRules.of(
        declaring(PROCESS, List.of(participants)), references);
  }

  private static List<ValidationIssue> of(Participant... participants) {
    return of(CollaborationReferences.none(), participants);
  }

  @Test
  void aProcessWithoutCollaborationHasNothingToCheck() {
    assertEquals(List.of(),
        CollaborationRules.of(PROCESS, CollaborationReferences.none()));
    assertEquals(List.of(),
        MessageFlowRules.of(PROCESS, CollaborationReferences.none()));
  }

  @Test
  void acceptsTheProcessAndABlackBox() {
    assertEquals(List.of(), of(store(), supplier()));
  }

  @Test
  void onlyOneParticipantIsTheProcessItself() {
    Participant again = Participant.of("p-2", null, TestCollaborations.SELF)
        .withOutline(true);

    List<ValidationIssue> issues = of(store(), again);

    assertEquals(List.of("participant-self-repeated:p-2"), keys(issues));
    assertEquals("p-2", issues.get(0).itemId());
    assertTrue(issues.get(0).isError());
    assertEquals("O participante \"p-2\" repete o próprio processo, que só"
        + " pode ser um participante.", issues.get(0).message());
  }

  @Test
  void onlyOnePoolIsDrawnWithoutAnOutline() {
    Participant bare = supplier().withOutline(false);

    List<ValidationIssue> issues = of(store(), bare);

    assertEquals(List.of("pool-outline-repeated:p-fornecedor"),
        keys(issues));
    assertEquals("O Pool do participante \"Fornecedor\" está sem contorno, e"
        + " só um Pool pode ficar assim.", issues.get(0).message());
    assertEquals(List.of(), of(store().withOutline(true), bare));
  }

  @Test
  void theVersionOfAnotherProcessMustExistInTheWorkspace() {
    Participant seller = using("p-vendas", "process-7", 2);
    CollaborationReferences read = CollaborationReferences.of(List.of(),
        PublishedGraphs.of(Map.of(new VersionRef("process-7", 2), PROCESS)));

    List<ValidationIssue> missing = of(store(), seller);

    assertEquals(List.of("participant-process-unknown:p-vendas"),
        keys(missing));
    assertEquals("O participante \"p-vendas\" usa a versão 2 do processo"
        + " \"Vender\", que não existe neste espaço de trabalho.",
        missing.get(0).message());
    assertEquals(List.of(), of(read, store(), seller));
    assertEquals(List.of("participant-process-unknown:p-vendas"),
        keys(of(read, using("p-vendas", "process-7", 3))));
  }

  @Test
  void aParticipantCitesCompaniesAndRolesOfTheWorkspace() {
    CollaborationReferences read = CollaborationReferences.of(
        List.of(partner("pe-acme", PartnerType.ENTITY),
            partner("pr-venda", PartnerType.ROLE)),
        PublishedGraphs.none());

    assertEquals(List.of(), of(read, store(), supplier()
        .withPartners(List.of("pe-acme"), List.of("pr-venda"))));
  }

  @Test
  void refusesThePartnerThatDoesNotExistOrIsOfTheOtherType() {
    CollaborationReferences read = CollaborationReferences.of(
        List.of(partner("pe-acme", PartnerType.ENTITY)),
        PublishedGraphs.none());
    Participant citing = supplier().withPartners(
        List.of("pe-acme", "sumiu", "sumiu", " "),
        List.of("pe-acme", "sumiu"));

    List<ValidationIssue> issues = of(read, store(), citing);

    assertEquals(List.of(
        "partner-unknown:p-fornecedor:partnerEntityRefs:sumiu",
        "partner-unknown:p-fornecedor:partnerEntityRefs: ",
        "partner-unknown:p-fornecedor:partnerRoleRefs:pe-acme",
        "partner-unknown:p-fornecedor:partnerRoleRefs:sumiu"),
        keys(issues));
    assertEquals("partnerEntityRefs", issues.get(0).field());
    assertEquals("p-fornecedor", issues.get(0).itemId());
    assertEquals("O participante \"Fornecedor\" cita uma empresa que não"
        + " existe nos parceiros deste espaço de trabalho.",
        issues.get(0).message());
    assertEquals("O participante \"Fornecedor\" cita um papel que não existe"
        + " nos parceiros deste espaço de trabalho.",
        issues.get(2).message());
  }

  @Test
  void theIdsOfTheCollaborationAreUniqueAmongAllDeclarations() {
    Declarations errors = new Declarations(List.of(),
        List.of(new ErrorDeclaration("p-loja", "Falha", null, null, List.of(),
            Map.of())),
        List.of());
    Graph graph = PROCESS.withDeclarations(errors.withCollaboration(
        Collaboration.of("mf", List.of(store(), supplier()),
            List.of(flow("p-fornecedor", pool("p-loja"),
                pool("p-fornecedor")),
                flow("mf", pool("p-fornecedor"), pool("p-loja"))))));

    assertEquals(List.of("duplicate-declaration-id:p-loja",
        "duplicate-declaration-id:p-fornecedor",
        "duplicate-declaration-id:mf"), keys(DeclarationRules.of(graph)));
  }

  /** A validação do processo inteiro traz as regras das duas classes. */
  @Test
  void theValidationOfTheProcessIncludesTheCollaboration() {
    Graph graph = declaring(PROCESS,
        List.of(store(), using("p-vendas", "process-7", 2)),
        flow("mf", at("p-loja", "s"), pool("p-vendas")));
    GraphValidator validator = new GraphValidator(new FakeExpressions());

    List<ValidationIssue> issues = validator.validate(graph,
        PublishedGraphs.none(), WorkspaceConnections.none());
    List<ValidationIssue> read = validator.validate(graph,
        PublishedGraphs.none(), WorkspaceConnections.none(),
        CollaborationReferences.of(List.of(), PublishedGraphs
            .of(Map.of(new VersionRef("process-7", 2), PROCESS))));

    assertEquals("participant-process-unknown",
        issue(issues, "participant-process-unknown:p-vendas").code());
    assertEquals(List.of("message-flow-end-not-allowed:mf:sourceRef"),
        keys(read));
  }

  @Test
  void listsThePartnersAVersionCitesOnce() {
    Graph graph = declaring(PROCESS, List.of(
        store().withPartners(List.of("pe-acme"), List.of()),
        supplier().withPartners(List.of("pe-acme", "pe-beta", " "),
            List.of("pr-venda"))));

    assertEquals(Set.of(new PartnerId("pe-acme"), new PartnerId("pe-beta"),
        new PartnerId("pr-venda")), VersionPartners.of(graph));
    assertEquals(Set.of(), VersionPartners.of(PROCESS));
  }
}
