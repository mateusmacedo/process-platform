package dev.processplatform.access.adapters.in.rest;

import java.util.List;

import dev.processplatform.access.core.domain.model.AgentRegistration;
import dev.processplatform.access.core.domain.model.DisplayName;
import dev.processplatform.access.core.domain.model.PersonId;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** O cadastro inteiro do agente, na criação e na alteração. */
public record AgentRequest(
    @NotBlank @Size(max = DisplayName.MAX_LENGTH) String name,
    @NotBlank String supervisorId,
    @NotNull @Valid ProfileChoice profile,
    @NotBlank String provider,
    @NotNull @Size(max = MAX_ITEMS) List<@NotBlank String> reads,
    @NotNull @Size(max = MAX_ITEMS) List<@NotBlank String> writes,
    @NotNull @Size(max = MAX_ITEMS) List<@NotBlank String> actions) {

  private static final int MAX_ITEMS = 30;

  public record ProfileChoice(@NotBlank String name,
      @NotNull @Min(1) Integer version) {
  }

  AgentRegistration registration() {
    return new AgentRegistration(name, new PersonId(supervisorId),
        profile.name(), profile.version(), provider, reads, writes, actions);
  }
}
