package dev.processplatform.assistance.core.domain.model;

import java.util.List;
import java.util.Objects;

import dev.processplatform.assistance.core.AssistanceError;

/**
 * O pedido da pessoa: a intenção, o texto, as respostas já dadas, a base e a
 * seleção. O texto é dado, e nada escrito nele autoriza uma operação.
 */
public record SuggestionRequest(SuggestionIntent intent, String text,
    List<GivenAnswer> answers, SuggestionBase base,
    SuggestionSelection selection) {

  public SuggestionRequest {
    Objects.requireNonNull(intent, "intent");
    Objects.requireNonNull(base, "base");
    Objects.requireNonNull(selection, "selection");
    answers = List.copyOf(answers);
    if (text == null || text.isBlank()) {
      throw AssistanceError.invalidField("text", "Descreva o que você quer.");
    }
    if (!base.hasProcess() && intent != SuggestionIntent.DESCRIBE_PROCESS) {
      throw AssistanceError.invalidField("base.processId",
          "Informe o processo que está aberto.");
    }
    selection.requireFor(intent);
  }

  /** Recusa o texto e as respostas que, somados, passam do limite. */
  public void requireTextUpTo(int limit) {
    int length = text.length();
    for (GivenAnswer answer : answers) {
      length += answer.length();
    }
    if (length > limit) {
      throw AssistanceError.invalidField("text",
          "O texto e as respostas passam de " + limit + " caracteres.");
    }
  }
}
