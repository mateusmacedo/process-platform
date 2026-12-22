package dev.processplatform.run.adapters.in.rest;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * O sinal que a pessoa manda para a espera por evento: a ativação que espera
 * e o evento.
 */
public record SignalBody(@NotBlank @Size(max = 200) String activationId,
    @NotBlank @Size(max = 500) String eventName) {
}
