package dev.processplatform.assistance.core.domain.model;

import static dev.processplatform.assistance.core.domain.model.ContractFields.EXPLANATION;
import static dev.processplatform.assistance.core.domain.model.ContractFields.OPEN_QUESTIONS;
import static dev.processplatform.assistance.core.domain.model.ContractFields.OPERATIONS;
import static dev.processplatform.assistance.core.domain.model.ContractFields.SOURCE_EXCERPT;
import static dev.processplatform.assistance.core.domain.model.ContractFields.TYPE;
import static dev.processplatform.assistance.core.domain.model.ContractFields.UNDERSTANDING;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;

import dev.processplatform.inference.domain.model.OutputShape;
import dev.processplatform.inference.domain.model.ToolDefinition;
import dev.processplatform.inference.domain.model.ToolKind;

/**
 * Uma ferramenta de entrega de parte: o que o modelo preenche e a parte que os
 * argumentos viram. A forma de cada uma é um pedaço do contrato da proposta.
 *
 * <p>
 * INVARIANT: os argumentos chegam já conferidos contra a forma de
 * {@link #definition()}, pelo laço.
 */
public final class PartTool {

  private static final String DECLARE_UNDERSTANDING = "declare_understanding";
  private static final String ASK_QUESTION = "ask_question";
  private static final String EXPLAIN = "explain";
  private static final String REVISE_OPERATION = "revise_operation";
  private static final String REPLACES = "replaces";
  private static final String REASON = "reason";

  private final ToolDefinition definition;
  private final PartKind kind;
  private final OperationType operation;
  private final PartTool revised;

  private PartTool(String name, String description, PartKind kind,
      OperationType operation, OutputShape.ObjectOf input) {
    this.definition = new ToolDefinition(name, description, ToolKind.PART,
        input);
    this.kind = kind;
    this.operation = operation;
    this.revised = null;
  }

  /**
   * NOTE: a revisão pede o mesmo conteúdo da entrega que ela troca, mais o
   * número da parte trocada e o motivo.
   */
  private PartTool(String name, String description, PartTool revised) {
    OutputShape.ObjectOf content = revised.definition.input();
    Map<String, OutputShape> fields = new LinkedHashMap<>(content.properties());
    fields.put(REPLACES, new OutputShape.Text(
        "O número (seq) da parte aceita que esta substitui"));
    fields.put(REASON, new OutputShape.Text("Por que a parte muda"));
    this.definition = new ToolDefinition(name, description, ToolKind.PART,
        new OutputShape.ObjectOf(content.description(), fields));
    this.kind = PartKind.REVISION;
    this.operation = null;
    this.revised = revised;
  }

  /** As ferramentas da intenção, na ordem em que o modelo as recebe. */
  public static List<PartTool> offeredTo(SuggestionIntent intent) {
    List<PartTool> offered = new ArrayList<>();
    offered.add(understandingTool());
    for (OperationType type : OperationType.values()) {
      if (intent.allows(type)) {
        offered.add(operationTool(type));
      }
    }
    offered.add(new PartTool(ASK_QUESTION,
        "Pergunta à pessoa o que falta saber", PartKind.QUESTION, null,
        ProposalContract.openQuestion()));
    offered.add(new PartTool(EXPLAIN, "Explica por que a proposta é assim",
        PartKind.EXPLANATION, null, ProposalContract.explanation()));
    offered.addAll(revisionsOf(offered, intent));
    return offered;
  }

  public ToolDefinition definition() {
    return definition;
  }

  /** A parte dos argumentos, ainda sem número. */
  public SuggestionPart partOf(Map<String, Object> arguments) {
    return revised == null ? contentPart(arguments) : revisionPart(arguments);
  }

  private SuggestionPart revisionPart(Map<String, Object> arguments) {
    Map<String, Object> content = new LinkedHashMap<>(arguments);
    content.remove(REPLACES);
    content.remove(REASON);
    return revised.contentPart(content).revising(
        seqOf((String) arguments.get(REPLACES)),
        (String) arguments.get(REASON));
  }

  // WHY: o que não é número não aponta parte nenhuma, e a conferência recusa
  // com o código de referência desconhecida, que o modelo sabe corrigir.
  private static int seqOf(String replaces) {
    try {
      return Integer.parseInt(replaces.strip());
    } catch (NumberFormatException notANumber) {
      return 0;
    }
  }

  private SuggestionPart contentPart(Map<String, Object> arguments) {
    return switch (kind) {
      case UNDERSTANDING -> part(null, null,
          (String) arguments.get(UNDERSTANDING), null,
          (String) arguments.get(SOURCE_EXCERPT));
      case OPERATION -> operationPart(arguments);
      case QUESTION -> part(
          contentWith(OPEN_QUESTIONS, List.of(arguments)).openQuestions()
              .get(0),
          "");
      case EXPLANATION -> part(null, null, "",
          contentWith(EXPLANATION, arguments).explanation(), "");
      case REVISION, EXAMPLE -> throw new IllegalStateException(
          "Nenhuma ferramenta entrega " + kind.value());
    };
  }

  private SuggestionPart operationPart(Map<String, Object> arguments) {
    Map<String, Object> typed = new LinkedHashMap<>(arguments);
    if (operation != null) {
      typed.put(TYPE, operation.value());
    }
    ProposalContract.operation().properties()
        .forEach((name, shape) -> typed.putIfAbsent(name, shape.blank()));
    ProposedOperation proposed = contentWith(OPERATIONS, List.of(typed))
        .operations().get(0);
    return part(proposed, null, "", null, proposed.source());
  }

  private SuggestionPart part(OpenQuestion question, String excerpt) {
    return new SuggestionPart(0, kind, null, question, "", null, null, excerpt,
        0, "");
  }

  private SuggestionPart part(ProposedOperation proposed, OpenQuestion question,
      String understanding, Explanation explanation, String excerpt) {
    return new SuggestionPart(0, kind, proposed, question, understanding, null,
        explanation, excerpt, 0, "");
  }

  private static Proposal contentWith(String field, Object value) {
    Explanation nothing = new Explanation("", List.of(), List.of(),
        new FieldSuggestion("", ""));
    Map<String, Object> content = new LinkedHashMap<>(
        new Proposal(List.of(), List.of(), List.of(), nothing).toValues());
    content.put(field, value);
    return Proposal.ofValues(content);
  }

  private static List<PartTool> revisionsOf(List<PartTool> delivering,
      SuggestionIntent intent) {
    Map<PartKind, PartTool> byKind = new LinkedHashMap<>();
    delivering.forEach(tool -> byKind.put(tool.kind, tool));
    List<PartTool> revisions = new ArrayList<>();
    revisions.add(new PartTool("revise_understanding",
        "Troca um entendimento já entregue",
        byKind.get(PartKind.UNDERSTANDING)));
    if (byKind.containsKey(PartKind.OPERATION)) {
      revisions.add(new PartTool(REVISE_OPERATION,
          "Troca uma operação já entregue", anyOperationTool(intent)));
    }
    revisions.add(new PartTool("revise_question",
        "Troca uma pergunta já entregue", byKind.get(PartKind.QUESTION)));
    revisions.add(new PartTool("revise_explanation",
        "Troca uma explicação já entregue", byKind.get(PartKind.EXPLANATION)));
    return revisions;
  }

  private static PartTool anyOperationTool(SuggestionIntent intent) {
    OutputShape.ObjectOf operation = ProposalContract.operation();
    Map<String, OutputShape> fields = new LinkedHashMap<>(
        operation.properties());
    List<String> allowed = Stream.of(OperationType.values())
        .filter(intent::allows).map(OperationType::value).toList();
    fields.put(TYPE, new OutputShape.Choice("A operação revisada", allowed));
    return new PartTool(REVISE_OPERATION, "Operação revisada",
        PartKind.OPERATION, null,
        new OutputShape.ObjectOf(operation.description(), fields));
  }

  private static PartTool understandingTool() {
    Map<String, OutputShape> fields = new LinkedHashMap<>();
    fields.put(UNDERSTANDING,
        new OutputShape.Text("O que foi entendido do pedido"));
    fields.put(SOURCE_EXCERPT, new OutputShape.Text(
        "O trecho do texto da pessoa em que isso se apoia, ou vazio"));
    return new PartTool(DECLARE_UNDERSTANDING,
        "Diz o que entendeu antes de propor", PartKind.UNDERSTANDING, null,
        new OutputShape.ObjectOf("O entendimento", fields));
  }

  // WHY: campo vazio também é texto gerado, e pedir os do contrato inteiro em
  // cada chamada fazia um desenho comum passar do limite de saída da volta.
  private static PartTool operationTool(OperationType type) {
    OutputShape.ObjectOf operation = ProposalContract.operation();
    Map<String, OutputShape> fields = new LinkedHashMap<>(
        operation.properties());
    fields.keySet().removeIf(field -> !type.uses(field));
    String name = type.value().replaceAll("([A-Z])", "_$1")
        .toLowerCase(Locale.ROOT);
    return new PartTool(name,
        "Propõe a operação " + type.value() + " no desenho",
        PartKind.OPERATION, type,
        new OutputShape.ObjectOf("Uma mudança no desenho", fields));
  }
}
