package dev.processplatform.assistance.core.domain.model;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

import dev.processplatform.assistance.core.AssistanceError;

/**
 * O pedido da pessoa: a intenção, o texto, as respostas já dadas, a base e a
 * seleção. O texto é dado, e nada escrito nele autoriza uma operação.
 *
 * @param target
 *          o campo de tarefa a preencher, só no {@code fillField}, que aceita o
 *          texto em branco e a base sem processo
 */
public record SuggestionRequest(SuggestionIntent intent, String text,
    List<GivenAnswer> answers, SuggestionBase base,
    SuggestionSelection selection, Optional<FillTarget> target) {

  private static final String TARGET_FIELD = "target";

  public SuggestionRequest {
    Objects.requireNonNull(intent, "intent");
    Objects.requireNonNull(base, "base");
    Objects.requireNonNull(selection, "selection");
    Objects.requireNonNull(target, TARGET_FIELD);
    boolean fillsAField = intent == SuggestionIntent.FILL_FIELD;
    if (fillsAField && text == null) {
      text = "";
    }
    answers = List.copyOf(answers);
    if (!fillsAField && (text == null || text.isBlank())) {
      throw AssistanceError.invalidField("text", "Descreva o que você quer.");
    }
    if (!base.hasProcess() && !fillsAField
        && intent != SuggestionIntent.DESCRIBE_PROCESS) {
      throw AssistanceError.invalidField("base.processId",
          "Informe o processo que está aberto.");
    }
    requireTargetOnlyToFill(fillsAField, target);
    selection.requireFor(intent);
  }

  private static void requireTargetOnlyToFill(boolean fillsAField,
      Optional<FillTarget> target) {
    if (fillsAField && target.isEmpty()) {
      throw AssistanceError.invalidField(TARGET_FIELD,
          "Informe o campo que você quer preencher.");
    }
    if (!fillsAField && target.isPresent()) {
      throw AssistanceError.invalidField(TARGET_FIELD,
          "Só o pedido de preenchimento leva um campo de tarefa.");
    }
  }

  /** O pedido sobre o desenho, que não tem campo de tarefa a preencher. */
  public SuggestionRequest(SuggestionIntent intent, String text,
      List<GivenAnswer> answers, SuggestionBase base,
      SuggestionSelection selection) {
    this(intent, text, answers, base, selection, Optional.empty());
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
