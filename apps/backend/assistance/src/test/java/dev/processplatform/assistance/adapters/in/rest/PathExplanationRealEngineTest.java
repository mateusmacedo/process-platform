package dev.processplatform.assistance.adapters.in.rest;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.assistance.core.application.service.PathSamples;
import dev.processplatform.assistance.core.domain.model.PathExplanation;
import dev.processplatform.assistance.core.domain.model.PathExplanationSources;
import dev.processplatform.process.cel.CelExpressionEngine;

/** O pedido de R$ 1.000,00 com o motor de expressão de verdade. */
class PathExplanationRealEngineTest {

  @Test
  void findsTheValueThatTheConditionAboveOneThousandReads() {
    PathExplanation explanation = PathExplanation.of(
        new PathExplanationSources(PathSamples.card(),
            Optional.of(PathSamples.run()),
            List.of(PathSamples.decided(PathSamples.EVENT,
                PathSamples.DECISION, "demais")),
            false, Optional.of(PathSamples.graph()), List.of(), false,
            List.of(), List.of()),
        new CelExpressionEngine(), Instant.parse("2026-12-29T12:00:00Z"));

    PathExplanation.Statement decision = explanation.statements().stream()
        .filter(statement -> statement
            .kind() == PathExplanation.StatementKind.DECISION)
        .findFirst().orElseThrow();
    assertEquals(List.of(new PathExplanation.Datum("pedido", "valor", "Valor",
        1000.0, false)), decision.data());
    assertEquals(List.of("demais"), decision.takenExits());
  }
}
