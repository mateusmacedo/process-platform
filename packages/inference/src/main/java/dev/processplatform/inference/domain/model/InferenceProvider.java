package dev.processplatform.inference.domain.model;

import java.util.Arrays;
import java.util.Optional;

/** As empresas que respondem pelo modelo, cada uma com o adaptador dela. */
public enum InferenceProvider {
  ANTHROPIC("anthropic"),
  OPENAI("openai");

  private final String value;

  InferenceProvider(String value) {
    this.value = value;
  }

  public String value() {
    return value;
  }

  public static Optional<InferenceProvider> of(String value) {
    return Arrays.stream(values())
        .filter(provider -> provider.value.equals(value)).findFirst();
  }
}
