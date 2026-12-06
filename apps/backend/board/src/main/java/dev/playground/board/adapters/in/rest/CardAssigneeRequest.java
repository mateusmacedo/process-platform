package dev.playground.board.adapters.in.rest;

import dev.playground.board.core.domain.model.PersonId;
import jakarta.validation.constraints.NotBlank;

/** A pessoa do workspace, pelo ID interno, que passa a ser a responsável. */
public record CardAssigneeRequest(@NotBlank String personId) {

  PersonId person() {
    return new PersonId(personId);
  }
}
