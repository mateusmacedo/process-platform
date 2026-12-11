package dev.playground.board.adapters.in.rest;

import dev.playground.board.core.domain.model.BindingKey;
import jakarta.validation.constraints.NotBlank;

/** O vínculo do quadro cuja versão em uso a execução manual segue. */
public record CardRunRequest(@NotBlank String bindingKey) {

  BindingKey binding() {
    return new BindingKey(bindingKey);
  }
}
