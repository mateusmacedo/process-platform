package dev.processplatform.inference.langchain4j;

import java.net.URI;
import java.util.Objects;

/**
 * O que muda de um modelo para outro. {@code reasoningEffort} vazio não vai no
 * pedido.
 *
 * <p>
 * WHY: a aplicação usa {@link #openAi} e {@link #anthropic}, com o endereço
 * constante; o construtor, que aceita outro endereço, é o do teste.
 */
public record ProviderSettings(String modelName, URI endpoint,
    TokenPrices prices, String reasoningEffort, boolean strictTools) {

  public static final URI OPENAI_ENDPOINT = URI
      .create("https://api.openai.com/v1");
  public static final URI ANTHROPIC_ENDPOINT = URI
      .create("https://api.anthropic.com/v1");

  private static final String OPENAI_EFFORT = "medium";

  public ProviderSettings {
    Objects.requireNonNull(modelName, "modelName");
    Objects.requireNonNull(endpoint, "endpoint");
    Objects.requireNonNull(prices, "prices");
    Objects.requireNonNull(reasoningEffort, "reasoningEffort");
    if (modelName.isBlank()) {
      throw new IllegalArgumentException("o modelo precisa de nome");
    }
  }

  public static ProviderSettings openAi(String modelName, TokenPrices prices) {
    return new ProviderSettings(modelName, OPENAI_ENDPOINT, prices,
        OPENAI_EFFORT, true);
  }

  public static ProviderSettings anthropic(String modelName,
      TokenPrices prices) {
    return new ProviderSettings(modelName, ANTHROPIC_ENDPOINT, prices, "",
        true);
  }

  public ProviderSettings withStrictTools(boolean strict) {
    return new ProviderSettings(modelName, endpoint, prices, reasoningEffort,
        strict);
  }
}
