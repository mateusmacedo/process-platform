package dev.processplatform.access.core.application.service;

import static dev.processplatform.access.core.application.service.LegalWorkspace.ANA;
import static dev.processplatform.access.core.application.service.LegalWorkspace.BIA;
import static dev.processplatform.access.core.application.service.LegalWorkspace.CAIO;
import static dev.processplatform.access.core.application.service.LegalWorkspace.ID;
import static dev.processplatform.access.core.application.service.LegalWorkspace.READER;
import static dev.processplatform.access.core.application.service.LegalWorkspace.assertFails;
import static dev.processplatform.access.core.application.service.LegalWorkspace.await;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import dev.processplatform.access.core.AccessError.Code;
import dev.processplatform.access.core.domain.model.DirectoryReference;
import dev.processplatform.access.core.domain.model.DirectoryResolution;
import dev.processplatform.access.core.domain.model.DirectoryResolution.Gap;
import dev.processplatform.access.core.domain.model.GroupKind;
import dev.processplatform.access.core.domain.model.ReferenceKind;
import dev.processplatform.access.core.domain.model.WorkspaceId;

class ResolveDirectoryTest {

  private final LegalWorkspace legal = new LegalWorkspace();
  private final ResolveDirectory resolveDirectory = new ResolveDirectory(
      legal.workspaces, legal.roles, legal.memberships, legal.groups,
      legal.people);

  @Test
  void findsAPersonByTheIdAndByTheEmail() {
    assertEquals(people("p-ana", "p-bia"), resolve(reference(
        ReferenceKind.PERSON, null, "p-ana", "BIA@example.com")));
  }

  @ParameterizedTest
  @CsvSource({"ROLE,r-reader,r-reader", "ROLE,LEITOR,r-reader",
      "GROUP,g-sales,g-sales", "GROUP,vendas,g-sales",
      "POSITION,Vendas,g-position", "UNIT,filial sul,g-south"})
  void findsARoleOrAGroupByTheIdOrByTheName(ReferenceKind kind, String value,
      String id) {
    legal.group("g-sales", GroupKind.GROUP, "Vendas", ANA);
    legal.group("g-position", GroupKind.POSITION, "Vendas", ANA);
    legal.group("g-south", GroupKind.UNIT, "Filial Sul", ANA);

    assertEquals(new DirectoryResolution(kind, List.of(id), null),
        resolve(reference(kind, null, value)));
  }

  @Test
  void findsTheManagerOfTheUnitOfAPerson() {
    legal.join(CAIO, READER);
    legal.group("g-south", GroupKind.UNIT, "Filial Sul", ANA, BIA);
    legal.group("g-north", GroupKind.UNIT, "Filial Norte", CAIO);
    legal.group("g-manager", GroupKind.POSITION, "Gestor", BIA, CAIO);

    assertEquals(people("p-bia"), resolve(
        reference(ReferenceKind.POSITION, "p-ana", "Gestor")));
    assertEquals(people("p-bia"), resolve(
        reference(ReferenceKind.POSITION, "ana@example.com", "Gestor")));
  }

  @Test
  void countsEveryUnitOfWhoIsInTwo() {
    legal.join(CAIO, READER);
    legal.group("g-south", GroupKind.UNIT, "Filial Sul", ANA, BIA);
    legal.group("g-north", GroupKind.UNIT, "Filial Norte", ANA, CAIO);
    legal.group("g-manager", GroupKind.POSITION, "Gestor", BIA, CAIO);

    assertEquals(people("p-bia", "p-caio"), resolve(
        reference(ReferenceKind.POSITION, "p-ana", "Gestor")));
  }

  @Test
  void narrowsARoleAUnitAndThePeopleThemselves() {
    legal.group("g-south", GroupKind.UNIT, "Filial Sul", ANA, BIA);

    assertEquals(people("p-bia"),
        resolve(reference(ReferenceKind.ROLE, "p-ana", "Gestor")));
    assertEquals(people("p-ana", "p-bia"),
        resolve(reference(ReferenceKind.UNIT, "p-ana", "Filial Sul")));
    assertEquals(people("p-bia"),
        resolve(reference(ReferenceKind.PERSON, "p-ana", "p-bia")));
  }

  @Test
  void saysThatNobodyIsLeftWhenTheUnitHasNoOneWithThePosition() {
    legal.group("g-south", GroupKind.UNIT, "Filial Sul", ANA);
    legal.group("g-manager", GroupKind.POSITION, "Gestor", BIA);

    assertEquals(nobody(Gap.NO_MEMBER), resolve(
        reference(ReferenceKind.POSITION, "p-ana", "Gestor")));
    assertEquals(nobody(Gap.NO_MEMBER), resolve(
        reference(ReferenceKind.POSITION, "p-bia", "Gestor")));
  }

  @Test
  void leavesOutWhoIsDeactivated() {
    legal.group("g-south", GroupKind.UNIT, "Filial Sul", ANA, BIA);
    legal.group("g-manager", GroupKind.POSITION, "Gestor", BIA);
    await(legal.people.changeActive(BIA, false));

    assertEquals(nobody(Gap.NO_MEMBER), resolve(
        reference(ReferenceKind.POSITION, "p-ana", "Gestor")));
    assertEquals(nobody(Gap.UNKNOWN_REFERENCE),
        resolve(reference(ReferenceKind.PERSON, null, "p-bia")));
  }

  @Test
  void keepsWhatItFoundAndSaysThatAValueDoesNotExist() {
    assertEquals(
        new DirectoryResolution(ReferenceKind.PERSON, List.of("p-ana"),
            Gap.UNKNOWN_REFERENCE),
        resolve(reference(ReferenceKind.PERSON, null, "p-ana",
            "ninguem@example.com")));
    assertEquals(
        new DirectoryResolution(ReferenceKind.GROUP, List.of(),
            Gap.UNKNOWN_REFERENCE),
        resolve(reference(ReferenceKind.GROUP, null, "Vendas")));
  }

  @Test
  void keepsTheUnknownValueWhenTheSearchIsNarrowed() {
    legal.group("g-south", GroupKind.UNIT, "Filial Sul", ANA, BIA);

    assertEquals(
        new DirectoryResolution(ReferenceKind.PERSON, List.of("p-bia"),
            Gap.UNKNOWN_REFERENCE),
        resolve(reference(ReferenceKind.ROLE, "p-ana", "Gestor", "Diretor")));
  }

  @Test
  void doesNotRevealWhoIsOutsideTheWorkspace() {
    legal.group("g-manager", GroupKind.POSITION, "Gestor", BIA);

    assertEquals(nobody(Gap.UNKNOWN_REFERENCE), resolve(
        reference(ReferenceKind.PERSON, null, "caio@example.com")));
    assertEquals(nobody(Gap.UNKNOWN_REFERENCE), resolve(
        reference(ReferenceKind.POSITION, "p-caio", "Gestor")));
  }

  @Test
  void answersEachReferenceInTheOrderOfTheRequest() {
    assertEquals(
        List.of(new DirectoryResolution(ReferenceKind.ROLE,
            List.of("r-reader"), null), people("p-ana"),
            nobody(Gap.UNKNOWN_REFERENCE)),
        await(resolveDirectory.execute(ID,
            List.of(reference(ReferenceKind.ROLE, null, "Leitor"),
                reference(ReferenceKind.PERSON, null, "p-ana"),
                reference(ReferenceKind.PERSON, null, "p-gone")))));
  }

  @Test
  void reportsAnUnknownWorkspace() {
    assertFails(Code.NOT_FOUND,
        resolveDirectory.execute(new WorkspaceId("w-unknown"),
            List.of(reference(ReferenceKind.ROLE, null, "Leitor"))));
  }

  private DirectoryResolution resolve(DirectoryReference reference) {
    return await(resolveDirectory.execute(ID, List.of(reference))).getFirst();
  }

  private static DirectoryReference reference(ReferenceKind kind,
      String sameUnitAs, String... values) {
    return new DirectoryReference(kind, List.of(values), sameUnitAs);
  }

  private static DirectoryResolution people(String... ids) {
    return new DirectoryResolution(ReferenceKind.PERSON, List.of(ids), null);
  }

  private static DirectoryResolution nobody(Gap gap) {
    return new DirectoryResolution(ReferenceKind.PERSON, List.of(), gap);
  }
}
