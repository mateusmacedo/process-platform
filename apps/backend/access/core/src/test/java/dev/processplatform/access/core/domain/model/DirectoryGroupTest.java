package dev.processplatform.access.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.AccessError.Code;

class DirectoryGroupTest {

  private static final GroupId ID = new GroupId("g-1");
  private static final PersonId ANA = new PersonId("p-ana");
  private static final PersonId BIA = new PersonId("p-bia");
  private static final DirectoryGroup SALES = new DirectoryGroup(ID,
      GroupKind.GROUP, "Vendas", Set.of(ANA, BIA), 3);

  private static void assertFails(Code code, Executable action) {
    assertEquals(code, assertThrows(AccessError.class, action).code());
  }

  private static Set<PersonId> people(int howMany) {
    Set<PersonId> people = new HashSet<>();
    for (int index = 0; index < howMany; index++) {
      people.add(new PersonId("p-" + index));
    }
    return people;
  }

  @Test
  void theKindCodesAreTheContractOfTheDirectory() {
    assertEquals(List.of("group", "position", "unit"),
        Arrays.stream(GroupKind.values()).map(GroupKind::code).toList());
    assertEquals(GroupKind.POSITION, GroupKind.fromCode("position"));
    assertFails(Code.INVALID_INPUT, () -> GroupKind.fromCode("organization"));
  }

  @Test
  void aNewGroupIsUnsavedAndMayHaveNobody() {
    DirectoryGroup created = DirectoryGroup.create(ID, GroupKind.UNIT,
        " Filial Sul ", Set.of());

    assertEquals("Filial Sul", created.name());
    assertEquals(Set.of(), created.members());
    assertEquals(0, created.version());
  }

  @Test
  void needsANameWithinTheLimit() {
    assertFails(Code.INVALID_INPUT, () -> SALES.changedTo(" ", Set.of()));
    assertFails(Code.INVALID_INPUT, () -> SALES
        .changedTo("x".repeat(DisplayName.MAX_LENGTH + 1), Set.of()));
  }

  @Test
  void limitsHowManyPeopleItHolds() {
    assertEquals(DirectoryGroup.MAX_MEMBERS,
        SALES.changedTo("Vendas", people(DirectoryGroup.MAX_MEMBERS))
            .members().size());
    assertFails(Code.INVALID_INPUT, () -> SALES.changedTo("Vendas",
        people(DirectoryGroup.MAX_MEMBERS + 1)));
  }

  @Test
  void comparesTheNameWithoutCase() {
    assertEquals("vendas", SALES.normalizedName());
  }

  @Test
  void changesTheNameAndThePeopleKeepingTheKindAndTheVersion() {
    assertEquals(
        new DirectoryGroup(ID, GroupKind.GROUP, "Comercial", Set.of(BIA), 3),
        SALES.changedTo("Comercial", Set.of(BIA)));
  }

  @Test
  void knowsWhoItIncludesAndLetsAPersonLeave() {
    DirectoryGroup left = SALES.without(ANA);

    assertTrue(SALES.includes(ANA));
    assertFalse(left.includes(ANA));
    assertEquals(Set.of(BIA), left.members());
    assertEquals(3, left.version());
  }

  @Test
  void countsOnlyWhoParticipatesInTheWorkspace() {
    assertEquals(Set.of(ANA),
        SALES.among(Set.of(ANA, new PersonId("p-caio"))).members());
  }

  @Test
  void takesTheVersionItWasSavedWith() {
    assertEquals(4, SALES.savedAs(4).version());
  }
}
