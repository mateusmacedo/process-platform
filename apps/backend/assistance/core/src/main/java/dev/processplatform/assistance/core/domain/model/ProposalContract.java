package dev.processplatform.assistance.core.domain.model;

import static dev.processplatform.assistance.core.domain.model.ContractFields.AFTER;
import static dev.processplatform.assistance.core.domain.model.ContractFields.ASSIGNEE;
import static dev.processplatform.assistance.core.domain.model.ContractFields.BEFORE;
import static dev.processplatform.assistance.core.domain.model.ContractFields.BRANCH_ID;
import static dev.processplatform.assistance.core.domain.model.ContractFields.BYPASSED_APPROVALS;
import static dev.processplatform.assistance.core.domain.model.ContractFields.CHANGED_STEPS;
import static dev.processplatform.assistance.core.domain.model.ContractFields.DATA_KEY;
import static dev.processplatform.assistance.core.domain.model.ContractFields.DATA_NODE_ID;
import static dev.processplatform.assistance.core.domain.model.ContractFields.EDGE_ID;
import static dev.processplatform.assistance.core.domain.model.ContractFields.EXAMPLES;
import static dev.processplatform.assistance.core.domain.model.ContractFields.EXPECTED_BRANCH_ID;
import static dev.processplatform.assistance.core.domain.model.ContractFields.EXPECTED_VISIBLE;
import static dev.processplatform.assistance.core.domain.model.ContractFields.EXPLANATION;
import static dev.processplatform.assistance.core.domain.model.ContractFields.FIELD_ID;
import static dev.processplatform.assistance.core.domain.model.ContractFields.FIELD_SUGGESTION;
import static dev.processplatform.assistance.core.domain.model.ContractFields.FIELD_TYPE;
import static dev.processplatform.assistance.core.domain.model.ContractFields.ID;
import static dev.processplatform.assistance.core.domain.model.ContractFields.ITEM_ID;
import static dev.processplatform.assistance.core.domain.model.ContractFields.KEY;
import static dev.processplatform.assistance.core.domain.model.ContractFields.KIND;
import static dev.processplatform.assistance.core.domain.model.ContractFields.LABEL;
import static dev.processplatform.assistance.core.domain.model.ContractFields.LIMITATIONS;
import static dev.processplatform.assistance.core.domain.model.ContractFields.NODE_ID;
import static dev.processplatform.assistance.core.domain.model.ContractFields.OPEN_QUESTIONS;
import static dev.processplatform.assistance.core.domain.model.ContractFields.OPERATIONS;
import static dev.processplatform.assistance.core.domain.model.ContractFields.OPERATOR;
import static dev.processplatform.assistance.core.domain.model.ContractFields.OPTIONS;
import static dev.processplatform.assistance.core.domain.model.ContractFields.PARTIAL;
import static dev.processplatform.assistance.core.domain.model.ContractFields.PORT;
import static dev.processplatform.assistance.core.domain.model.ContractFields.QUESTION;
import static dev.processplatform.assistance.core.domain.model.ContractFields.REFERENCES;
import static dev.processplatform.assistance.core.domain.model.ContractFields.REQUIRED;
import static dev.processplatform.assistance.core.domain.model.ContractFields.SOURCE;
import static dev.processplatform.assistance.core.domain.model.ContractFields.TARGET_ID;
import static dev.processplatform.assistance.core.domain.model.ContractFields.TEXT;
import static dev.processplatform.assistance.core.domain.model.ContractFields.TYPE;
import static dev.processplatform.assistance.core.domain.model.ContractFields.UNGUARANTEED_DATA;
import static dev.processplatform.assistance.core.domain.model.ContractFields.VALUE;
import static dev.processplatform.assistance.core.domain.model.ContractFields.VALUES;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import dev.processplatform.inference.domain.model.OutputShape;
import dev.processplatform.inference.domain.model.OutputShape.Choice;
import dev.processplatform.inference.domain.model.OutputShape.Flag;
import dev.processplatform.inference.domain.model.OutputShape.ListOf;
import dev.processplatform.inference.domain.model.OutputShape.ObjectOf;
import dev.processplatform.inference.domain.model.OutputShape.Text;
import dev.processplatform.process.graph.domain.model.NodeField;

/**
 * O contrato da sugestão com o modelo: a forma que cada fornecedor tem de
 * devolver e a leitura dela. A descrição de cada campo vai junto da forma, e é
 * por ela que o modelo sabe o que escrever.
 */
final class ProposalContract {

  static final ObjectOf SHAPE = proposal();

  private ProposalContract() {
  }

  /** Recusa com {@code out_of_contract} o que não cabe na forma. */
  static Proposal read(Map<String, Object> output) {
    if (SHAPE.mismatch("", output).isPresent()) {
      throw new RefusedProposal(SuggestionFailure.OUT_OF_CONTRACT);
    }
    ShapedObject proposal = new ShapedObject(output);
    List<ProposedOperation> operations = new ArrayList<>();
    for (ShapedObject operation : proposal.objects(OPERATIONS)) {
      operations.add(readOperation(operation));
    }
    List<OpenQuestion> questions = new ArrayList<>();
    for (ShapedObject question : proposal.objects(OPEN_QUESTIONS)) {
      questions.add(new OpenQuestion(question.text(QUESTION),
          question.texts(OPTIONS), question.text(NODE_ID)));
    }
    List<ProposedExample> examples = new ArrayList<>();
    for (ShapedObject example : proposal.objects(EXAMPLES)) {
      examples.add(readExample(example));
    }
    return new Proposal(operations, questions, examples,
        readExplanation(proposal.object(EXPLANATION)));
  }

  /** A proposta guardada, com o que a conferência acrescentou a ela. */
  static Proposal readStored(Map<String, Object> values) {
    Map<String, Object> answer = new LinkedHashMap<>(values);
    answer.remove(BYPASSED_APPROVALS);
    answer.remove(CHANGED_STEPS);
    answer.remove(UNGUARANTEED_DATA);
    answer.remove(PARTIAL);
    ShapedObject stored = new ShapedObject(values);
    List<String> bypassed = values.containsKey(BYPASSED_APPROVALS)
        ? stored.texts(BYPASSED_APPROVALS)
        : List.of();
    List<StepChange> changes = new ArrayList<>();
    if (values.containsKey(CHANGED_STEPS)) {
      for (ShapedObject change : stored.objects(CHANGED_STEPS)) {
        changes.add(new StepChange(change.text(NODE_ID), change.map(BEFORE),
            change.map(AFTER)));
      }
    }
    List<UnguaranteedData> unguaranteed = new ArrayList<>();
    if (values.containsKey(UNGUARANTEED_DATA)) {
      for (ShapedObject data : stored.objects(UNGUARANTEED_DATA)) {
        unguaranteed.add(new UnguaranteedData(data.text(NODE_ID),
            data.text(BRANCH_ID), data.text(DATA_NODE_ID),
            data.text(DATA_KEY)));
      }
    }
    Proposal proposal = read(answer).reviewed(bypassed, changes, unguaranteed);
    return Boolean.TRUE.equals(values.get(PARTIAL))
        ? proposal.asPartial()
        : proposal;
  }

  /**
   * Recusa a proposta montada por partes que não poderia ser lida de volta.
   */
  static void requireShape(Proposal proposal) {
    if (SHAPE.mismatch("", ProposalWriter.write(proposal)).isPresent()) {
      throw new RefusedProposal(SuggestionFailure.OUT_OF_CONTRACT);
    }
  }

  private static ProposedOperation readOperation(ShapedObject from) {
    return new ProposedOperation(
        OperationType.of(from.text(TYPE)).orElseThrow(), from.text(ID),
        from.text(NODE_ID), from.text(PORT), from.text(TARGET_ID),
        from.text(EDGE_ID), from.text(BRANCH_ID), from.text(FIELD_ID),
        from.text(KIND), from.text(LABEL), from.text(SOURCE),
        from.text(FIELD_TYPE), from.text(KEY), from.flag(REQUIRED),
        from.texts(OPTIONS), from.text(DATA_NODE_ID), from.text(DATA_KEY),
        from.text(OPERATOR), from.text(VALUE), from.text(ASSIGNEE));
  }

  private static ProposedExample readExample(ShapedObject from) {
    List<ExampleValue> values = new ArrayList<>();
    for (ShapedObject value : from.objects(VALUES)) {
      values.add(new ExampleValue(value.text(NODE_ID), value.text(DATA_KEY),
          value.text(VALUE)));
    }
    return new ProposedExample(values, from.text(EXPECTED_BRANCH_ID),
        from.flag(EXPECTED_VISIBLE));
  }

  private static Explanation readExplanation(ShapedObject from) {
    List<DesignReference> references = new ArrayList<>();
    for (ShapedObject reference : from.objects(REFERENCES)) {
      references.add(new DesignReference(
          DesignReference.Kind.of(reference.text(KIND)),
          reference.text(NODE_ID), reference.text(ITEM_ID)));
    }
    ShapedObject suggestion = from.object(FIELD_SUGGESTION);
    return new Explanation(from.text(TEXT), references,
        from.texts(LIMITATIONS), new FieldSuggestion(
            suggestion.text(FIELD_ID), suggestion.text(VALUE)));
  }

  private static ObjectOf proposal() {
    Map<String, OutputShape> fields = new LinkedHashMap<>();
    fields.put(OPERATIONS, new ListOf(
        "As mudanças propostas no desenho; vazia quando falta uma resposta",
        operation()));
    fields.put(OPEN_QUESTIONS, new ListOf(
        "O que falta saber, da pergunta mais importante para a menos",
        openQuestion()));
    fields.put(EXAMPLES, new ListOf(
        "Casos que mostram a condição do ramo ou a regra do campo, com o da "
            + "fronteira; vazia quando a proposta não tem uma",
        example()));
    fields.put(EXPLANATION, explanation());
    return new ObjectOf("A proposta para o que a pessoa pediu", fields);
  }

  static ObjectOf operation() {
    Map<String, OutputShape> fields = new LinkedHashMap<>();
    fields.put(TYPE, new Choice(
        "O que a operação faz: addStep cria um bloco; insertStep cria um "
            + "bloco no meio de uma ligação; addBranch cria um ramo numa "
            + "decisão; addField cria um campo no formulário de uma tarefa "
            + "humana ou de uma aprovação, e nunca em outro bloco; connect "
            + "liga "
            + "dois blocos; setBranchComparison escreve a condição de um "
            + "ramo; setDefaultBranch marca, por nodeId e branchId, o ramo "
            + "seguido quando nenhuma condição vale; "
            + "setFieldRule diz quando um campo aparece e se é "
            + "obrigatório; setAssignee diz quem responde pelo bloco; "
            + "setDeadline define o prazo de um bloco; "
            + "setOutcome diz como o processo termina num Fim; "
            + "setActivity escolhe, em activities, a ação que uma tarefa "
            + "automatizada executa; setActivityInput preenche uma entrada "
            + "dessa ação; renameStep troca o nome de um bloco; reconnect "
            + "leva uma ligação a outro destino; disconnect remove uma "
            + "ligação; removeStep remove um bloco e as ligações dele",
        OperationType.codes()));
    fields.put(ID, new Text(
        "Identificador novo, inventado por você, do bloco, ramo ou campo que "
            + "a operação cria; vazio quando ela não cria nada"));
    fields.put(NODE_ID, new Text(
        "O bloco que a operação muda; em connect, o bloco de origem"));
    fields.put(PORT, new Text(
        "Em connect, a saída livre da origem; em insertStep, a saída do bloco "
            + "novo que segue adiante. Vale out na tarefa, no início e "
            + "na convergência, "
            + "approved ou rejected na aprovação e o identificador do ramo na "
            + "decisão"));
    fields.put(TARGET_ID, new Text(
        "Em connect e em reconnect, o bloco de destino"));
    fields.put(EDGE_ID, new Text("Em insertStep, a ligação que recebe o "
        + "bloco novo; em reconnect e disconnect, a ligação que muda"));
    fields.put(BRANCH_ID, new Text("Em setBranchComparison, o ramo"));
    fields.put(FIELD_ID, new Text("Em setFieldRule, o campo"));
    fields.put(KIND, new Choice(
        "O tipo do bloco criado; vazio nas outras operações",
        orBlank(StepBlocks.kindCodes())));
    fields.put(LABEL, new Text(
        "O nome do bloco, ramo ou campo criado; em renameStep, o nome novo; "
            + "em setOutcome, o nome do desfecho quando value é other, e "
            + "vazio nos outros"));
    fields.put(SOURCE, new Text(
        "O trecho do texto da pessoa que originou a operação, copiado como "
            + "está"));
    fields.put(FIELD_TYPE, new Choice(
        "O tipo do campo criado; vazio nas outras operações",
        orBlank(StepBlocks.FIELD_TYPES)));
    fields.put(KEY, new Text(
        "A chave do campo criado: minúsculas sem acento, com _ no lugar do "
            + "espaço; em setActivityInput, a chave da entrada"));
    fields.put(REQUIRED, new Flag(
        "Em addField e setFieldRule, se o preenchimento é obrigatório"));
    fields.put(OPTIONS, new ListOf("As opções do campo do tipo choice",
        new Text("Uma opção")));
    fields.put(DATA_NODE_ID, new Text(
        "Em setBranchComparison, o bloco anterior que deixa o dado comparado"));
    fields.put(DATA_KEY, new Text(
        "A chave do dado comparado; em setFieldRule, a de um campo anterior "
            + "do mesmo formulário"));
    fields.put(OPERATOR, new Choice(
        "A comparação; filled e empty perguntam só se há resposta",
        orBlank(ComparisonOperators.CODES)));
    fields.put(VALUE, new Text(
        "O valor comparado, pelo tipo do dado: número como a pessoa "
            + "escreveu (1.000,00, mil ou R$ 1.000), mas em algarismos quando "
            + "vier por extenso (dois mil vira 2.000), data como 2026-12-31, "
            + "true ou false na caixa de marcar e a opção como está escrita; "
            + "em setDeadline, quantidade inteira e unidade em inglês, como "
            + "2 days (minutes, hours, days ou weeks); em setOutcome, "
            + String.join(", ", NodeField.OUTCOME.options())
            + "; em setActivity, o activity da ação; em setActivityInput, o "
            + "texto da entrada, com cada dado de bloco anterior citado como "
            + "{{nodeId.dataKey}}"));
    fields.put(ASSIGNEE, new Text(
        "Em setAssignee, a pessoa ou o grupo como o texto diz"));
    return new ObjectOf(
        "Uma mudança no desenho; o campo que a operação não usa vem vazio",
        fields);
  }

  static ObjectOf openQuestion() {
    Map<String, OutputShape> fields = new LinkedHashMap<>();
    fields.put(QUESTION, new Text("A pergunta, em uma frase"));
    fields.put(OPTIONS, new ListOf(
        "As respostas possíveis, quando são poucas e conhecidas",
        new Text("Uma resposta")));
    fields.put(NODE_ID, new Text(
        "O bloco a que a pergunta se refere, ou vazio"));
    return new ObjectOf("Uma pergunta para a pessoa", fields);
  }

  private static ObjectOf example() {
    Map<String, OutputShape> value = new LinkedHashMap<>();
    value.put(NODE_ID, new Text(
        "O bloco que deixa o dado; vazio quando o dado é do formulário"));
    value.put(DATA_KEY, new Text("A chave do dado"));
    value.put(VALUE, new Text("O valor, escrito como em value da operação"));
    Map<String, OutputShape> fields = new LinkedHashMap<>();
    fields.put(VALUES, new ListOf("Os valores do caso",
        new ObjectOf("O valor de um dado", value)));
    fields.put(EXPECTED_BRANCH_ID, new Text(
        "O ramo que o caso segue; vazio na regra de campo"));
    fields.put(EXPECTED_VISIBLE, new Flag(
        "Se o campo aparece; falso na condição de ramo"));
    return new ObjectOf("Um caso para a pessoa conferir", fields);
  }

  static ObjectOf explanation() {
    Map<String, OutputShape> reference = new LinkedHashMap<>();
    reference.put(KIND, new Choice("O que é citado",
        DesignReference.Kind.codes()));
    reference.put(NODE_ID, new Text("O bloco citado ou o que tem o item"));
    reference.put(ITEM_ID, new Text("O ramo ou o campo; vazio no bloco"));
    Map<String, OutputShape> suggestion = new LinkedHashMap<>();
    suggestion.put(FIELD_ID, new Text("O campo, ou vazio"));
    suggestion.put(VALUE, new Text("O valor proposto, ou vazio"));
    Map<String, OutputShape> fields = new LinkedHashMap<>();
    fields.put(TEXT, new Text("O que a proposta faz, em até três frases"));
    fields.put(REFERENCES, new ListOf(
        "Os itens do desenho em que a explicação se apoia",
        new ObjectOf("Um item do desenho", reference)));
    fields.put(LIMITATIONS, new ListOf(
        "O que a proposta não resolve ou não dá para afirmar",
        new Text("Uma limitação")));
    fields.put(FIELD_SUGGESTION, new ObjectOf(
        "O valor para um campo do formulário aberto; vazio quando não foi "
            + "pedido",
        suggestion));
    return new ObjectOf("Por que a proposta é assim", fields);
  }

  private static List<String> orBlank(List<String> codes) {
    List<String> options = new ArrayList<>(codes);
    options.add("");
    return options;
  }
}
