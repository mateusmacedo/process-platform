package dev.processplatform.assistance.adapters.in.rest;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.JsonNode;
import dev.processplatform.assistance.core.AssistanceError;
import dev.processplatform.assistance.core.domain.model.FillTarget;
import dev.processplatform.assistance.core.domain.model.GivenAnswer;
import dev.processplatform.assistance.core.domain.model.SuggestionBase;
import dev.processplatform.assistance.core.domain.model.SuggestionIntent;
import dev.processplatform.assistance.core.domain.model.SuggestionRequest;
import dev.processplatform.assistance.core.domain.model.SuggestionSelection;
import dev.processplatform.process.document.GraphDocument;
import dev.processplatform.process.document.InvalidDocument;
import dev.processplatform.process.graph.domain.model.Graph;
import org.eclipse.microprofile.openapi.annotations.enums.SchemaType;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

/** O corpo do pedido de uma sugestão. */
public record SuggestionBody(String intent, String text, List<Answer> answers,
    Base base, Selection selection,
    @Schema(
        type = SchemaType.OBJECT) JsonNode document,
    @JsonInclude(JsonInclude.Include.NON_NULL) Target target) {

  public record Answer(String question, String answer) {
  }

  public record Base(String processId, long draftRevision, long editorChange,
      List<String> levelPath) {
  }

  public record Selection(String nodeId, String branchId, String fieldId) {
  }

  /** O campo de tarefa a preencher, só no {@code fillField}. */
  public record Target(String taskId, String fieldId) {
  }

  /**
   * WHY: o {@code null} escrito no JSON vale como ausente, para o resumo do
   * pedido sem desenho ser um só.
   */
  public SuggestionBody {
    if (document != null && document.isNull()) {
      document = null;
    }
  }

  /** O desenho em edição que veio no pedido, ou nulo sem ele. */
  Graph editingDesign() {
    if (document == null) {
      return null;
    }
    try {
      return GraphDocument.read(document).graph();
    } catch (InvalidDocument unreadable) {
      throw AssistanceError.invalidField("document",
          "O desenho em edição não pode ser lido.");
    }
  }

  SuggestionRequest toRequest() {
    SuggestionIntent asked = SuggestionIntent.of(intent)
        .orElseThrow(() -> AssistanceError.invalidField("intent",
            "Intenção desconhecida."));
    if (base == null) {
      throw AssistanceError.invalidField("base",
          "Informe de onde o pedido foi feito.");
    }
    return new SuggestionRequest(asked, text, givenAnswers(),
        new SuggestionBase(base.processId(), base.draftRevision(),
            base.editorChange(), orEmpty(base.levelPath())),
        selected(), filled());
  }

  private Optional<FillTarget> filled() {
    return Optional.ofNullable(target)
        .map(asked -> new FillTarget(asked.taskId(), asked.fieldId()));
  }

  private List<GivenAnswer> givenAnswers() {
    List<GivenAnswer> given = new ArrayList<>();
    for (Answer item : orEmpty(answers)) {
      if (item == null) {
        throw AssistanceError.invalidField("answers",
            "Cada resposta leva a pergunta e o que a pessoa respondeu.");
      }
      given.add(new GivenAnswer(item.question(), item.answer()));
    }
    return given;
  }

  private SuggestionSelection selected() {
    if (selection == null) {
      return SuggestionSelection.nothing();
    }
    return new SuggestionSelection(selection.nodeId(), selection.branchId(),
        selection.fieldId());
  }

  private static <T> List<T> orEmpty(List<T> given) {
    return given == null ? List.of() : given;
  }
}
