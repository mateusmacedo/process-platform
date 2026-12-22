package dev.processplatform.access.core.application.service;

import static dev.processplatform.access.core.application.service.LegalWorkspace.BIA;
import static dev.processplatform.access.core.application.service.LegalWorkspace.CAIO;
import static dev.processplatform.access.core.application.service.LegalWorkspace.READER;
import static dev.processplatform.access.core.application.service.LegalWorkspace.ROOT;
import static dev.processplatform.access.core.application.service.LegalWorkspace.actor;
import static dev.processplatform.access.core.application.service.LegalWorkspace.assertFails;
import static dev.processplatform.access.core.application.service.LegalWorkspace.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;

import org.junit.jupiter.api.Test;

import dev.processplatform.access.core.AccessError.Code;
import dev.processplatform.access.core.domain.model.ExternalIdentity;
import dev.processplatform.access.core.domain.model.Person;
import dev.processplatform.access.core.domain.model.PersonId;
import dev.processplatform.access.core.domain.model.Profile;
import dev.processplatform.access.core.domain.port.out.People;

class SearchPeopleTest {

  private final LegalWorkspace legal = new LegalWorkspace();
  private final SearchPeople searchPeople = new SearchPeople(
      new ListMyWorkspaces(legal.workspaces, legal.roles, legal.memberships),
      legal.people);

  private People.Results search(PersonId who, String text) {
    return await(searchPeople
        .execute(new SearchPeople.Command(actor(who), text, null)));
  }

  private static List<String> names(People.Results page) {
    return page.people().stream().map(person -> person.profile().name())
        .toList();
  }

  @Test
  void findsByNameOrEmailIgnoringCase() {
    assertEquals(List.of("Caio Reis"), names(search(BIA, "  CAIO ")));
    assertEquals(List.of("Ana Souza"), names(search(BIA, "ana@EXAMPLE")));
  }

  @Test
  void letsThePlatformAdministratorSearch() {
    People.Results page = await(searchPeople
        .execute(new SearchPeople.Command(ROOT, "example.com", null)));

    assertEquals(List.of("Ana Souza", "Bia Lima", "Caio Reis"), names(page));
    assertNull(page.nextCursor());
  }

  @Test
  void pagesTheResults() {
    for (int index = 0; index < SearchPeople.PAGE_SIZE; index++) {
      PersonId id = new PersonId("p-extra-" + (100 + index));
      await(legal.people.register(
          new Person(id, new Profile("Extra " + index, "")),
          new ExternalIdentity("https://issuer.test/pool", id.value())));
    }

    People.Results first = await(searchPeople
        .execute(new SearchPeople.Command(ROOT, "a", null)));
    People.Results second = await(searchPeople
        .execute(new SearchPeople.Command(ROOT, "a", first.nextCursor())));

    assertEquals(SearchPeople.PAGE_SIZE, first.people().size());
    assertEquals(3, second.people().size());
    assertNull(second.nextCursor());
  }

  @Test
  void refusesWhoDoesNotManageMembersAnywhere() {
    legal.join(CAIO, READER);

    assertFails(Code.FORBIDDEN, searchPeople
        .execute(new SearchPeople.Command(actor(CAIO), "ana", null)));
  }

  @Test
  void refusesAnEmptyOrTooLongText() {
    assertFails(Code.INVALID_INPUT,
        searchPeople.execute(new SearchPeople.Command(ROOT, "   ", null)));
    assertFails(Code.INVALID_INPUT,
        searchPeople.execute(new SearchPeople.Command(ROOT, null, null)));
    assertFails(Code.INVALID_INPUT, searchPeople.execute(
        new SearchPeople.Command(ROOT, "a".repeat(101), null)));
  }
}
