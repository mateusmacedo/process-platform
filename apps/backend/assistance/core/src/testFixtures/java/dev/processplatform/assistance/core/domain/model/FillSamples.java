package dev.processplatform.assistance.core.domain.model;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import dev.processplatform.idempotency.IdempotencyKey;
import dev.processplatform.process.graph.domain.model.Graph;

/**
 * A compra de um notebook em que a tarefa pede a justificativa: a tarefa, o
 * cartão, as fontes que saem deles, o pedido e as partes que o modelo entrega.
 */
public final class FillSamples {

  public static final String TASK = "t-1";
  public static final String CARD = "c-1";
  public static final String FIELD = "campo-motivo";
  public static final String FILE_FIELD = "campo-anexo";
  public static final String NUMBER_FIELD = "campo-quantidade";
  public static final String SHORT_FIELD = "campo-resumo";

  public static final String INSTRUCTIONS = "Justifique a compra acima do limite";
  public static final String EXPECTED = "Um motivo verificavel";
  public static final String DESCRIPTION = "Pedido de equipamento novo";
  public static final String CARD_TITLE = "Compra de notebook";
  public static final String MOTIVE = "O notebook atual nao liga mais";
  public static final String VALUE = "Compra porque o notebook atual nao liga mais";

  private FillSamples() {
  }

  public static List<FillTask.Field> fields() {
    return List.of(new FillTask.Field(FIELD, "long-text", "Justificativa"),
        new FillTask.Field(SHORT_FIELD, "text", "Resumo"),
        new FillTask.Field(FILE_FIELD, "file", "Orcamento"),
        new FillTask.Field(NUMBER_FIELD, "number", "Quantidade"));
  }

  /** A tarefa aberta, no prazo, sem posse, que a Ana pode responder. */
  public static FillTask task() {
    return task("open", true, Optional.empty(), Optional.empty());
  }

  public static FillTask task(String state, boolean eligible,
      Optional<String> claimedBy, Optional<Instant> dueAt) {
    return new FillTask(TASK, CARD, "Justificar compra", state, eligible,
        claimedBy, dueAt, Optional.of(INSTRUCTIONS), Optional.of(EXPECTED),
        Optional.of(DESCRIPTION), fields(),
        List.of(new LabelledValue("Valor", "1000"),
            new LabelledValue("Item", "Notebook")),
        0);
  }

  public static FillCard card() {
    return card(MOTIVE);
  }

  public static FillCard card(String description) {
    return new FillCard(CARD, CARD_TITLE, Optional.of(description),
        List.of(new LabelledValue("Centro de custo", "CC-42")));
  }

  public static List<FillSource> sources() {
    return List.of(
        new FillSource("s1", FillSource.Kind.TASK, "Instrucoes", INSTRUCTIONS),
        new FillSource("s2", FillSource.Kind.PROCESS, "Valor", "1000"),
        new FillSource("s3", FillSource.Kind.CARD, "Descricao", MOTIVE));
  }

  public static SuggestionRequest request(String text) {
    return new SuggestionRequest(SuggestionIntent.FILL_FIELD, text, List.of(),
        new SuggestionBase(null, 0, 0, List.of()),
        SuggestionSelection.nothing(),
        Optional.of(new FillTarget(TASK, FIELD)));
  }

  /**
   * A sugestão de preenchimento aguardando o modelo, montada sem passar pelo
   * pedido.
   */
  public static Suggestion pending(WorkspaceId workspace, PersonId person,
      String text, Instant now) {
    return pending(workspace, person, text, sources(), now);
  }

  /** A mesma sugestão com as fontes que o teste escolher. */
  public static Suggestion pending(WorkspaceId workspace, PersonId person,
      String text, List<FillSource> sources, Instant now) {
    SuggestionRequest request = request(text);
    return new Suggestion(
        SuggestionId.of(workspace, person, new IdempotencyKey("fill-key")),
        workspace, person, "hash-fill", SuggestionIntent.FILL_FIELD,
        request.base(), request.selection(),
        new SuggestionMaterial(request.text(), request.answers(), Graph.empty(),
            sources, request.target()),
        SuggestionStatus.PENDING, null, null, null, 0, null, now,
        now.plus(Duration.ofMinutes(2)), now.plus(Duration.ofHours(1)),
        SuggestionActivity.queued());
  }

  public static SuggestionPart understood(String excerpt) {
    return new SuggestionPart(0, PartKind.UNDERSTANDING, null, null,
        "O motivo da compra", null, null, excerpt, 0, "");
  }

  public static SuggestionPart valued(String fieldId, String value,
      String... limitations) {
    Explanation explanation = new Explanation("Valor tirado das fontes",
        List.of(), List.of(limitations), new FieldSuggestion(fieldId, value));
    return new SuggestionPart(0, PartKind.EXPLANATION, null, null, "", null,
        explanation, "", 0, "");
  }
}
