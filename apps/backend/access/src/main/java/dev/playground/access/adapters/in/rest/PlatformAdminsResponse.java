package dev.playground.access.adapters.in.rest;

import dev.playground.access.adapters.in.rest.PeopleResponse.PersonResponse;
import dev.playground.access.core.domain.model.Person;
import java.util.List;

/** As pessoas que administram a plataforma. */
public record PlatformAdminsResponse(List<PersonResponse> items) {

  static PlatformAdminsResponse of(List<Person> admins) {
    return new PlatformAdminsResponse(
        admins.stream().map(PersonResponse::of).toList());
  }
}
