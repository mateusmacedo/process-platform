package dev.processplatform.access.adapters.in.rest;

import java.util.List;

import dev.processplatform.access.core.domain.model.Person;
import dev.processplatform.access.core.domain.port.out.People;

/** Uma página da busca de pessoas; {@code nextCursor} é nulo na última. */
public record PeopleResponse(List<PersonResponse> items, String nextCursor) {

  public record PersonResponse(String id, String name, String email,
      boolean active) {

    static PersonResponse of(Person person) {
      return new PersonResponse(person.id().value(), person.profile().name(),
          person.profile().email(), person.active());
    }
  }

  static PeopleResponse of(People.Results results) {
    return new PeopleResponse(
        results.people().stream().map(PersonResponse::of).toList(),
        results.nextCursor());
  }
}
