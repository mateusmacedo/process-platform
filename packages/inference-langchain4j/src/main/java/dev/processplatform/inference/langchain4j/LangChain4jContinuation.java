package dev.processplatform.inference.langchain4j;

import dev.langchain4j.data.message.AiMessage;
import dev.processplatform.inference.domain.model.TurnContinuation;
import java.util.Objects;

/** A resposta do modelo como veio, só em memória, para a volta seguinte. */
record LangChain4jContinuation(AiMessage message,
    long outputTokens) implements TurnContinuation {

  LangChain4jContinuation {
    Objects.requireNonNull(message, "message");
  }

  @Override
  public String toString() {
    return "LangChain4jContinuation[outputTokens=" + outputTokens + "]";
  }
}
