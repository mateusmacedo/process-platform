package dev.processplatform.access.core.domain.model;

import java.util.Arrays;

import dev.processplatform.access.core.AccessError;

/** O fornecedor do modelo de linguagem que o agente usa. */
public enum ModelProvider {

  ANTHROPIC("anthropic"),
  OPENAI("openai");

  private final String code;

  ModelProvider(String code) {
    this.code = code;
  }

  public String code() {
    return code;
  }

  public static ModelProvider fromCode(String code) {
    return Arrays.stream(values())
        .filter(provider -> provider.code.equals(code)).findFirst()
        .orElseThrow(() -> AccessError.invalidField("provider",
            "O fornecedor do modelo não existe"));
  }
}
