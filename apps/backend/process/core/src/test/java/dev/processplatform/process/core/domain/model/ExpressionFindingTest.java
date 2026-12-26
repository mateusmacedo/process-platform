package dev.processplatform.process.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import dev.processplatform.process.graph.domain.model.ItemField;
import dev.processplatform.process.graph.domain.model.OfferedStep;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;

class ExpressionFindingTest {

  private static final DataContext EMPTY = new DataContext(List.of(), null,
      null);

  @Test
  void keepsTheWritingErrorOfTheLanguageWithoutTheFinalPeriod() {
    Optional<ExpressionFinding> withPeriod = ExpressionFinding
        .of(broken("Mal escrita."), "x", EMPTY);
    Optional<ExpressionFinding> withoutPeriod = ExpressionFinding
        .of(broken("Mal escrita"), "x", EMPTY);

    assertEquals(new ExpressionFinding(Severity.ERROR, "Mal escrita"),
        withPeriod.get());
    assertEquals(new ExpressionFinding(Severity.ERROR, "Mal escrita"),
        withoutPeriod.get());
  }

  @Test
  void findsNothingInAnExpressionThatReadsNoData() {
    assertEquals(Optional.empty(),
        ExpressionFinding.of(new FakeExpressions(), "1.0 + 2.0", EMPTY));
  }

  @Test
  void theFormExistsOnlyInTheRuleThatShowsAField() {
    assertEquals(
        Optional.of(new ExpressionFinding(Severity.ERROR,
            "\"formulario\" só existe na regra de exibição de um campo; use "
                + "etapas.<bloco>.<dado>")),
        ExpressionFinding.of(new FakeExpressions(), "formulario.tipo",
            EMPTY));
  }

  @ParameterizedTest
  @CsvSource(delimiter = '|', value = {
      "etapas.origem.cliente.telefone | cliente.telefone",
      "etapas.origem.cliente.endereco.rua | cliente.endereco.rua",
      "etapas.origem.itens.sku | itens.sku",
      "etapas.origem.prazo.dia | prazo"})
  void refusesThePathTheStructureOfTheStepDoesNotHave(String expression,
      String unknown) {
    assertEquals(
        Optional.of(new ExpressionFinding(Severity.ERROR,
            "o bloco Recebe não tem o dado \"" + unknown + "\"")),
        ExpressionFinding.of(new FakeExpressions(), expression,
            receivedOrder()));
  }

  @ParameterizedTest
  @ValueSource(strings = {"etapas.origem.cliente",
      "etapas.origem.cliente.nome", "etapas.origem.cliente.endereco.cidade",
      "etapas.origem.itens"})
  void readsInsideTheStructureOfTheStep(String expression) {
    assertEquals(Optional.empty(), ExpressionFinding
        .of(new FakeExpressions(), expression, receivedOrder()));
  }

  /** O que a tarefa que recebeu o pedido oferece às seguintes. */
  private static DataContext receivedOrder() {
    List<ItemField> fields = List.of(
        TestStructures.object("cliente", TestStructures.text("nome"),
            TestStructures.object("endereco",
                TestStructures.text("cidade"))),
        TestStructures.objects("itens", TestStructures.text("sku")));
    return new DataContext(List.of(new OfferedStep("r", "origem", "Recebe",
        List.of("cliente", "itens"), fields)), null, null);
  }

  private static ExpressionEngine broken(String message) {
    return new ExpressionEngine() {

      @Override
      public Evaluation evaluate(String expression, Scope scope) {
        return new NotEvaluated(message);
      }

      @Override
      public Check check(String expression) {
        return new Broken(message, 0);
      }
    };
  }
}
