package dev.processplatform.task.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import dev.processplatform.process.graph.domain.model.FieldCheck;
import dev.processplatform.process.graph.domain.model.FieldVerdict;

class FieldVerdictsTest {

  @Test
  void neverAcceptsADecisionWithoutTheVerdictOfACheckedField() {
    List<PendingCheck> pending = List.of(new PendingCheck("f-cnpj", "CNPJ",
        new FieldCheck("c-1", "/v1/{valor}", "não", FieldCheck.ALLOW), "11"));
    Map<String, FieldVerdict> none = Map.of();

    assertThrows(IllegalStateException.class,
        () -> FieldVerdicts.unchecked(pending, none));
  }
}
