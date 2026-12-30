package dev.processplatform.process.core.application.service;

import static dev.processplatform.process.core.application.service.Scenario.CLOCK;
import static dev.processplatform.process.core.application.service.Scenario.NOW;
import static dev.processplatform.process.core.application.service.Scenario.OTHER;
import static dev.processplatform.process.core.application.service.Scenario.WS;
import static dev.processplatform.process.core.application.service.Scenario.await;
import static dev.processplatform.process.core.application.service.Scenario.failureOf;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.core.ProcessError;
import dev.processplatform.process.core.domain.model.Partner;
import dev.processplatform.process.core.domain.model.PartnerChanges;
import dev.processplatform.process.core.domain.model.PartnerExtensions;
import dev.processplatform.process.core.domain.model.PartnerId;
import dev.processplatform.process.core.domain.model.PartnerType;
import dev.processplatform.process.core.domain.model.ProcessPermission;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

class PartnersTest {

  private static final String ENTITY = "entity";
  private static final String ROLE = "role";
  private static final PartnerExtensions TAX_ID = PartnerExtensions
      .of(Map.of("cnpj", "00.000.000/0001-00"));

  private final FakeGrants grants = new FakeGrants().allowAll(WS);
  private final InMemoryPartners partners = new InMemoryPartners();
  private final InMemoryReceipts receipts = new InMemoryReceipts();
  private final InMemoryDefinitions definitions = new InMemoryDefinitions(
      receipts);
  private final AtomicInteger ids = new AtomicInteger();

  private Uni<Partner> creating(WorkspaceId workspace, String type,
      String name) {
    return new CreatePartner(grants, partners, CLOCK,
        () -> new PartnerId("p-" + ids.incrementAndGet()), receipts)
        .execute(new CreatePartner.Command(workspace, type, name,
            "Descrição de " + name, TAX_ID, Scenario.key()));
  }

  private Partner created(String type, String name) {
    return await(creating(WS, type, name));
  }

  private Uni<Partner> changing(Partner read, String type,
      PartnerChanges changes) {
    return new ChangePartner(grants, partners, CLOCK, receipts)
        .execute(new ChangePartner.Command(WS, read.id(), type, changes,
            read.revision(), Scenario.key()));
  }

  private Uni<List<Partner>> listing(String type) {
    return new ListPartners(grants, partners)
        .execute(new ListPartners.Command(WS, type));
  }

  private Uni<Partner> viewing(WorkspaceId workspace, PartnerId id) {
    return new ViewPartner(grants, partners, definitions)
        .execute(new ViewPartner.Command(workspace, id))
        .map(ViewPartner.Result::partner);
  }

  private Uni<Void> removing(PartnerId id, long revision) {
    return new RemovePartner(grants, partners, definitions, receipts)
        .execute(new RemovePartner.Command(WS, id, revision, Scenario.key()));
  }

  private static PartnerChanges rename(String name) {
    return new PartnerChanges(name, null, null);
  }

  private static List<String> namesOf(List<Partner> listed) {
    return listed.stream().map(Partner::name).toList();
  }

  @Test
  void createsAPartnerAndReadsItBackWithEverythingItWasGiven() {
    Partner company = created(ENTITY, "Acme");

    Partner read = await(viewing(WS, company.id()));

    assertEquals(new PartnerId("p-1"), read.id());
    assertEquals(PartnerType.ENTITY, read.type());
    assertEquals("Descrição de Acme", read.description());
    assertEquals(TAX_ID, read.extensions());
    assertEquals(NOW, read.createdAt());
    assertEquals(company, read);
  }

  @Test
  void refusesAnUnknownTypeAndAMissingName() {
    assertEquals(ProcessError.Code.INVALID_INPUT,
        failureOf(creating(WS, "empresa", "Acme")));
    assertEquals(ProcessError.Code.INVALID_INPUT,
        failureOf(creating(WS, null, "Acme")));
    assertEquals(ProcessError.Code.INVALID_INPUT,
        failureOf(creating(WS, ENTITY, " ")));
    assertEquals(0, partners.size());
  }

  @Test
  void refusesANameAnotherPartnerOfTheSameTypeHas() {
    created(ENTITY, "Acme");

    assertEquals(ProcessError.Code.CONFLICT,
        failureOf(creating(WS, ENTITY, " ACME ")));
    assertEquals(1, partners.size());
  }

  @Test
  void acceptsTheSameNameInTheOtherTypeAndInAnotherWorkspace() {
    grants.allowAll(OTHER);
    created(ENTITY, "Banco");

    assertEquals("Banco", created(ROLE, "Banco").name());
    assertEquals("Banco", await(creating(OTHER, ENTITY, "Banco")).name());
    assertEquals(3, partners.size());
  }

  @Test
  void listsThePartnersOfTheWorkspaceByTypeAndName() {
    grants.allowAll(OTHER);
    created(ROLE, "Banco");
    created(ENTITY, "Zeta");
    created(ENTITY, "acme");
    await(creating(OTHER, ENTITY, "Alheia"));

    assertEquals(List.of("acme", "Zeta", "Banco"),
        namesOf(await(listing(null))));
    assertEquals(List.of("acme", "Zeta"), namesOf(await(listing(ENTITY))));
    assertEquals(List.of("Banco"), namesOf(await(listing(ROLE))));
  }

  @Test
  void refusesAListOfAnUnknownType() {
    assertEquals(ProcessError.Code.INVALID_INPUT, failureOf(listing("")));
  }

  @Test
  void letsWhoReadsProcessesOrManagesTheWorkspaceReadThePartners() {
    Partner company = created(ENTITY, "Acme");

    for (ProcessPermission permission : List.of(ProcessPermission.READ,
        ProcessPermission.MANAGE_WORKSPACE)) {
      grants.allow(WS, permission);

      assertEquals(List.of(company), await(listing(null)));
      assertEquals(company, await(viewing(WS, company.id())));
    }
  }

  @Test
  void refusesThePartnersToWhoNeitherReadsProcessesNorManages() {
    Partner company = created(ENTITY, "Acme");
    grants.allow(WS, ProcessPermission.CREATE);

    assertEquals(ProcessError.Code.FORBIDDEN, failureOf(listing(null)));
    assertEquals(ProcessError.Code.FORBIDDEN,
        failureOf(viewing(WS, company.id())));
  }

  @Test
  void refusesEveryChangeWithoutTheManagePermission() {
    Partner company = created(ENTITY, "Acme");
    grants.allow(WS, ProcessPermission.READ, ProcessPermission.CREATE,
        ProcessPermission.UPDATE, ProcessPermission.PUBLISH);

    assertEquals(ProcessError.Code.FORBIDDEN,
        failureOf(creating(WS, ENTITY, "Outra")));
    assertEquals(ProcessError.Code.FORBIDDEN,
        failureOf(changing(company, null, rename("Outra"))));
    assertEquals(ProcessError.Code.FORBIDDEN,
        failureOf(removing(company.id(), company.revision())));
    assertEquals(company, partners.get(WS, company.id()));
  }

  @Test
  void answersNotFoundForAPartnerOfAnotherWorkspaceOrMissing() {
    Partner company = created(ENTITY, "Acme");
    grants.allowAll(OTHER);

    assertEquals(ProcessError.Code.NOT_FOUND,
        failureOf(viewing(OTHER, company.id())));
    assertEquals(ProcessError.Code.NOT_FOUND,
        failureOf(removing(new PartnerId("p-9"), 1)));
  }

  @Test
  void renamesThePartnerInTheNextRevision() {
    Partner company = created(ENTITY, "Acme");

    Partner renamed = await(changing(company, ENTITY, rename("Acme Papéis")));

    assertEquals("Acme Papéis", renamed.name());
    assertEquals(company.description(), renamed.description());
    assertEquals(2, renamed.revision());
    assertEquals(renamed, partners.get(WS, company.id()));
  }

  @Test
  void answersTheSamePartnerWhenTheChangeKeepsEverything() {
    Partner company = created(ENTITY, "Acme");

    assertSame(company, await(changing(company, null, rename("Acme"))));
    assertEquals(1, partners.get(WS, company.id()).revision());
  }

  @Test
  void refusesChangingTheType() {
    Partner company = created(ENTITY, "Acme");

    assertEquals(ProcessError.Code.INVALID_INPUT,
        failureOf(changing(company, ROLE, rename("Acme"))));
  }

  @Test
  void refusesRenamingToANameOfTheSameType() {
    created(ENTITY, "Acme");
    Partner other = created(ENTITY, "Zeta");

    assertEquals(ProcessError.Code.CONFLICT,
        failureOf(changing(other, null, rename("acme"))));
    assertEquals(other, partners.get(WS, other.id()));
  }

  @Test
  void refusesAChangeOrARemovalOverAnOldRevision() {
    Partner read = created(ENTITY, "Acme");
    await(changing(read, null, rename("Acme Papéis")));

    assertEquals(ProcessError.Code.PRECONDITION_FAILED,
        failureOf(changing(read, null, rename("Outra"))));
    assertEquals(ProcessError.Code.PRECONDITION_FAILED,
        failureOf(removing(read.id(), read.revision())));
    assertEquals(1, partners.size());
  }

  @Test
  void removesThePartnerAndFreesItsName() {
    Partner company = created(ENTITY, "Acme");

    await(removing(company.id(), company.revision()));

    assertEquals(0, partners.size());
    assertEquals("Acme", created(ENTITY, "Acme").name());
  }
}
