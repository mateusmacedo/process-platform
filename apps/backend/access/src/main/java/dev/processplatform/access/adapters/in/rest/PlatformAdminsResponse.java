package dev.processplatform.access.adapters.in.rest;

import java.util.List;

import dev.processplatform.access.adapters.in.rest.PeopleResponse.PersonResponse;
import dev.processplatform.access.core.domain.model.Person;

/** As pessoas que administram a plataforma. */
public record PlatformAdminsResponse(List<PersonResponse> items) {

  static PlatformAdminsResponse of(List<Person> admins) {
    return new PlatformAdminsResponse(
        admins.stream().map(PersonResponse::of).toList());
  }
}
