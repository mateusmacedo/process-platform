package dev.processplatform.process.graph.domain.model;

import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;

/**
 * A ficha de um acontecimento e a etapa em que ela está, já localizadas, com
 * o que o avanço precisa: o processo, o estado e a linguagem de expressão.
 */
record RunTarget(RunLevel plan, RunState state, RunToken token,
    RunPlace place, ExpressionEngine expressions) {

  RunStep step() {
    return place.step();
  }
}
