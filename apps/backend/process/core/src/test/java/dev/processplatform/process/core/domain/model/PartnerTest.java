package dev.processplatform.process.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import dev.processplatform.process.core.ProcessError;

class PartnerTest {

  private static final PartnerId ID = new PartnerId("p-1");
  private static final WorkspaceId WS = new WorkspaceId("w-1");
  private static final Instant CREATED = Instant.parse("2026-12-25T10:00:00Z");
  private static final Instant LATER = Instant.parse("2026-12-25T11:00:00Z");
  private static final PartnerExtensions TAX_ID = PartnerExtensions
      .of(Map.of("cnpj", "00.000.000/0001-00"));

  private static Partner partner(PartnerType type, String name,
      String description) {
    return Partner.create(ID, WS, type, name, description, TAX_ID, CREATED);
  }

  private static Partner acme() {
    return partner(PartnerType.ENTITY, "Acme", "Fornecedora de papel");
  }

  private static ProcessError.Code codeOf(Runnable failing) {
    return assertThrows(ProcessError.class, failing::run).code();
  }

  @ParameterizedTest
  @EnumSource(PartnerType.class)
  void createsAPartnerOfEachTypeInTheFirstRevision(PartnerType type) {
    Partner created = partner(type, "Acme", "Fornecedora de papel");

    assertEquals(ID, created.id());
    assertEquals(type, created.type());
    assertEquals("Acme", created.name());
    assertEquals("Fornecedora de papel", created.description());
    assertEquals(TAX_ID, created.extensions());
    assertEquals(CREATED, created.createdAt());
    assertEquals(CREATED, created.updatedAt());
    assertEquals(1, created.revision());
  }

  @Test
  void findsTheTypeByItsCode() {
    assertEquals(Optional.of(PartnerType.ENTITY), PartnerType.of("entity"));
    assertEquals(Optional.of(PartnerType.ROLE), PartnerType.of("role"));
    assertEquals(Optional.empty(), PartnerType.of("empresa"));
  }

  @ParameterizedTest
  @NullSource
  @ValueSource(strings = {"", "   ", "\u00A0"})
  void refusesAPartnerWithoutAName(String name) {
    assertEquals(ProcessError.Code.INVALID_INPUT,
        codeOf(() -> partner(PartnerType.ENTITY, name, null)));
  }

  @Test
  void refusesANameOrADescriptionAboveTheLimit() {
    String longName = "a".repeat(Partner.MAX_NAME_LENGTH + 1);
    String longDescription = "a".repeat(Partner.MAX_DESCRIPTION_LENGTH + 1);

    assertEquals(ProcessError.Code.INVALID_INPUT,
        codeOf(() -> partner(PartnerType.ROLE, longName, null)));
    assertEquals(ProcessError.Code.INVALID_INPUT,
        codeOf(() -> partner(PartnerType.ROLE, "Banco", longDescription)));
  }

  @Test
  void trimsTheNameAndTheDescription() {
    Partner created = partner(PartnerType.ROLE, "  Banco  ", " Paga ");

    assertEquals("Banco", created.name());
    assertEquals("Paga", created.description());
  }

  @ParameterizedTest
  @NullSource
  @ValueSource(strings = {"", "  "})
  void readsABlankDescriptionAsNone(String description) {
    assertNull(partner(PartnerType.ROLE, "Banco", description).description());
  }

  @Test
  void comparesNamesWithoutCaseOrSpaces() {
    assertEquals(acme().nameKey(),
        partner(PartnerType.ENTITY, " ACME ", null).nameKey());
  }

  @Test
  void changesOnlyWhatCameInTheNextRevision() {
    Partner read = acme();

    Partner renamed = read.change(new PartnerChanges("Acme Papéis", null,
        null), LATER);

    assertEquals("Acme Papéis", renamed.name());
    assertEquals(read.description(), renamed.description());
    assertEquals(read.extensions(), renamed.extensions());
    assertEquals(read.type(), renamed.type());
    assertEquals(CREATED, renamed.createdAt());
    assertEquals(LATER, renamed.updatedAt());
    assertEquals(2, renamed.revision());
  }

  @Test
  void changesTheDescriptionAndTheExtensions() {
    PartnerExtensions other = PartnerExtensions.of(Map.of("filiais", 3));

    Partner described = acme().change(new PartnerChanges(null, "Gráfica",
        null), LATER);
    Partner extended = acme().change(new PartnerChanges(null, null, other),
        LATER);

    assertEquals("Gráfica", described.description());
    assertEquals(2, described.revision());
    assertEquals(other, extended.extensions());
    assertEquals(2, extended.revision());
  }

  @Test
  void clearsTheDescriptionAndTheExtensions() {
    Partner cleared = acme().change(
        new PartnerChanges(null, "", PartnerExtensions.none()), LATER);

    assertNull(cleared.description());
    assertEquals(PartnerExtensions.none(), cleared.extensions());
  }

  @Test
  void staysTheSamePartnerWhenNothingChanges() {
    Partner read = acme();

    assertSame(read,
        read.change(new PartnerChanges(null, null, null), LATER));
    assertSame(read, read.change(
        new PartnerChanges("Acme", "Fornecedora de papel", TAX_ID), LATER));
  }

  @Test
  void refusesAChangeOverAnOldRevision() {
    Partner read = acme();

    assertDoesNotThrow(() -> read.requireRevision(1));
    assertEquals(ProcessError.Code.PRECONDITION_FAILED,
        codeOf(() -> read.requireRevision(2)));
  }

  @Test
  void refusesARevisionBelowTheFirst() {
    assertThrows(IllegalArgumentException.class,
        () -> new Partner(ID, WS, PartnerType.ENTITY, "Acme", null, TAX_ID,
            CREATED, CREATED, 0));
  }

  @Test
  void refusesABlankId() {
    assertThrows(IllegalArgumentException.class, () -> new PartnerId(" "));
  }
}
