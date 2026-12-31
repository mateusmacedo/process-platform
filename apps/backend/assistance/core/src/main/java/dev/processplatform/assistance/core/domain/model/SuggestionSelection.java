package dev.processplatform.assistance.core.domain.model;

import dev.processplatform.assistance.core.AssistanceError;

/**
 * O que está selecionado no editor: um bloco e, dentro dele, um ramo ou um
 * campo. Vazio é nada selecionado.
 */
public record SuggestionSelection(String nodeId, String branchId,
    String fieldId) {

  private static final SuggestionSelection NOTHING = new SuggestionSelection(
      "", "", "");

  public SuggestionSelection {
    nodeId = optional(nodeId, "o bloco selecionado");
    branchId = optional(branchId, "o ramo selecionado");
    fieldId = optional(fieldId, "o campo selecionado");
    if (nodeId.isEmpty() && !(branchId.isEmpty() && fieldId.isEmpty())) {
      throw AssistanceError.invalidField("selection.nodeId",
          "O ramo e o campo selecionados precisam do bloco deles.");
    }
  }

  public static SuggestionSelection nothing() {
    return NOTHING;
  }

  boolean hasNode() {
    return !nodeId.isEmpty();
  }

  void requireFor(SuggestionIntent intent) {
    if (intent == SuggestionIntent.EDIT_DEADLINE && nodeId.isEmpty()) {
      throw AssistanceError.invalidField("selection.nodeId",
          "Selecione o bloco que você quer ajustar.");
    }
    if (intent == SuggestionIntent.EDIT_BRANCH && branchId.isEmpty()) {
      throw AssistanceError.invalidField("selection.branchId",
          "Selecione o ramo que você quer ajustar.");
    }
    if (intent == SuggestionIntent.EDIT_FIELD && fieldId.isEmpty()) {
      throw AssistanceError.invalidField("selection.fieldId",
          "Selecione o campo que você quer ajustar.");
    }
  }

  private static String optional(String value, String what) {
    return value == null || value.isEmpty() ? "" : Identifier.of(value, what);
  }
}
