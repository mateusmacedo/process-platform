package dev.processplatform.assistance.core.domain.model;

import dev.processplatform.assistance.core.AssistanceError;

/**
 * A resposta da pessoa a uma pergunta de uma sugestão anterior. O pedido leva
 * todas as respostas já dadas, porque o serviço não guarda a conversa.
 */
public record GivenAnswer(String question, String answer) {

  public GivenAnswer {
    if (question == null || question.isBlank() || answer == null
        || answer.isBlank()) {
      throw AssistanceError.invalidField("answers",
          "Cada resposta leva a pergunta e o que a pessoa respondeu.");
    }
  }

  int length() {
    return question.length() + answer.length();
  }
}
