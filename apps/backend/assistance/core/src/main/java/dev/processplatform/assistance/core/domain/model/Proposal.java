package dev.processplatform.assistance.core.domain.model;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * O que o modelo propôs: operações no desenho, perguntas em aberto, exemplos e
 * a explicação. Nada aqui muda o processo: quem aplica é a pessoa.
 *
 * <p>
 * NOTE: as operações ficam na ordem em que se aplicam, a de
 * {@link OperationType}, qualquer que seja a ordem da resposta.
 *
 * <p>
 * INVARIANT: {@code bypassedApprovals} e {@code changedSteps} são da
 * conferência, e nunca da resposta do modelo: a aprovação que a proposta
 * contorna, que a pessoa precisa confirmar, e o antes e o depois de cada bloco
 * que já existia e muda num pedido sem seleção.
 *
 * <p>
 * INVARIANT: {@code unguaranteedData} também é da conferência: o dado que uma
 * condição lê de um bloco que pode não ter rodado.
 *
 * <p>
 * NOTE: {@code partial} é a proposta que a pessoa quis manter ao parar: o
 * conjunto passou na conferência, mas a geração não terminou.
 */
public record Proposal(List<ProposedOperation> operations,
    List<OpenQuestion> openQuestions, List<ProposedExample> examples,
    Explanation explanation, List<String> bypassedApprovals,
    List<StepChange> changedSteps, boolean partial,
    List<UnguaranteedData> unguaranteedData) {

  private static final String OMITTED_DATA = "Parte dos dados da tarefa ou do "
      + "cartão ficou de fora e não entrou na sugestão.";

  public Proposal {
    Objects.requireNonNull(explanation, "explanation");
    operations = operations.stream()
        .sorted(Comparator.comparing(ProposedOperation::type)).toList();
    openQuestions = List.copyOf(openQuestions);
    examples = List.copyOf(examples);
    bypassedApprovals = List.copyOf(bypassedApprovals);
    changedSteps = List.copyOf(changedSteps);
    unguaranteedData = List.copyOf(unguaranteedData);
  }

  /** A proposta sem aviso de dado que pode faltar. */
  public Proposal(List<ProposedOperation> operations,
      List<OpenQuestion> openQuestions, List<ProposedExample> examples,
      Explanation explanation, List<String> bypassedApprovals,
      List<StepChange> changedSteps, boolean partial) {
    this(operations, openQuestions, examples, explanation, bypassedApprovals,
        changedSteps, partial, List.of());
  }

  /** A proposta como o modelo a escreveu, antes da conferência. */
  Proposal(List<ProposedOperation> operations,
      List<OpenQuestion> openQuestions, List<ProposedExample> examples,
      Explanation explanation) {
    this(operations, openQuestions, examples, explanation, List.of(),
        List.of(), false);
  }

  /** Se a proposta escreve a condição deste ramo. */
  boolean compares(String nodeId, String branchId) {
    return operations.stream().anyMatch(operation -> operation
        .type() == OperationType.SET_BRANCH_COMPARISON
        && operation.nodeId().equals(nodeId)
        && operation.branchId().equals(branchId));
  }

  Proposal reviewed(List<String> bypassed, List<StepChange> changes) {
    return reviewed(bypassed, changes, unguaranteedData);
  }

  Proposal reviewed(List<String> bypassed, List<StepChange> changes,
      List<UnguaranteedData> unguaranteed) {
    return new Proposal(operations, openQuestions, examples, explanation,
        bypassed, changes, partial, unguaranteed);
  }

  /** A proposta que diz, quando algum dado ficou de fora, que ficou. */
  Proposal limitedBy(int omitted) {
    if (omitted == 0) {
      return this;
    }
    List<String> limitations = new ArrayList<>(explanation.limitations());
    limitations.add(OMITTED_DATA);
    Explanation limited = new Explanation(explanation.text(),
        explanation.references(), limitations, explanation.fieldSuggestion());
    return new Proposal(operations, openQuestions, examples, limited,
        bypassedApprovals, changedSteps, partial, unguaranteedData);
  }

  /** A mesma proposta, com os valores já na forma canônica. */
  Proposal withContents(List<ProposedOperation> canonicalOperations,
      List<ProposedExample> canonicalExamples) {
    return new Proposal(canonicalOperations, openQuestions, canonicalExamples,
        explanation, bypassedApprovals, changedSteps, partial,
        unguaranteedData);
  }

  /** A mesma proposta, marcada como parcial. */
  public Proposal asPartial() {
    return new Proposal(operations, openQuestions, examples, explanation,
        bypassedApprovals, changedSteps, true, unguaranteedData);
  }

  /**
   * A proposta em valores comuns, para ser guardada: a forma do contrato e, só
   * quando existem, o que a conferência acrescentou.
   */
  public Map<String, Object> toValues() {
    return ProposalWriter.write(this);
  }

  /** A proposta que {@link #toValues()} escreveu. */
  public static Proposal ofValues(Map<String, Object> values) {
    return ProposalContract.readStored(values);
  }

  boolean saysNothing() {
    return operations.isEmpty() && openQuestions.isEmpty()
        && explanation.text().isBlank()
        && explanation.limitations().isEmpty();
  }
}
