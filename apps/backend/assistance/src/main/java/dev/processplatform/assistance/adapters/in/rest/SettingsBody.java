package dev.processplatform.assistance.adapters.in.rest;

import dev.processplatform.assistance.core.AssistanceError;
import dev.processplatform.inference.domain.model.InferenceProvider;

/** A configuração nova do espaço, inteira. */
public record SettingsBody(Boolean enabled, String provider) {

  boolean requiredEnabled() {
    if (enabled == null) {
      throw AssistanceError.invalidField("enabled",
          "Informe se a operação fica ligada.");
    }
    return enabled;
  }

  InferenceProvider chosenProvider() {
    if (provider == null) {
      return null;
    }
    return InferenceProvider.of(provider)
        .orElseThrow(() -> AssistanceError.invalidField("provider",
            "Fornecedor desconhecido."));
  }
}
