package dev.processplatform.process.graph.domain.model;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Quando uma junção dispara, como o {@code engine-joins.ts} do painel: a
 * ficha em espera segue quando nenhuma outra ficha do nível consegue mais
 * chegar à junção. A regra vale para a sincronização paralela e para a
 * junção inclusiva.
 *
 * <p>
 * NOTE: como no painel, o alcance é calculado pelo grafo, e não pelo par da
 * junção ({@code pairId}): um laço de volta ou um caminho que nunca chega
 * mudam quando ela dispara.
 */
final class RunJoins {

  private RunJoins() {
  }

  /**
   * A junção que dispara agora, com todas as fichas paradas, ou
   * {@code null} sem nenhuma.
   *
   * <p>
   * WHY: junções que só esperam fichas paradas em outras junções esperariam
   * umas pelas outras para sempre; sem nenhuma que dispare pela regra, a de
   * espera mais antiga dispara e desfaz o impasse.
   */
  static RunPlace joinToFire(RunLevel plan, List<RunToken> tokens) {
    RunPlace stalled = null;
    for (String ref : waitingRefs(tokens)) {
      RunPlace join = RunPlace.locate(plan, ref);
      if (join == null) {
        continue;
      }
      List<RunToken> blockers = blockersOf(plan, tokens, join);
      if (blockers.isEmpty()) {
        return join;
      }
      if (stalled == null && allWaiting(blockers)) {
        stalled = join;
      }
    }
    return stalled;
  }

  /** Diz se uma ficha em {@code from} ainda consegue chegar à etapa. */
  static boolean canReach(RunPlace from, String targetRef) {
    Set<String> reached = new HashSet<>();
    Deque<RunPlace> pending = new ArrayDeque<>();
    pending.push(from);
    while (!pending.isEmpty()) {
      RunPlace current = pending.pop();
      for (RunStep.Way way : current.step().ways()) {
        RunPlace next = current.target(way);
        if (next != null && reached.add(next.ref())) {
          pending.push(next);
        }
      }
    }
    return reached.contains(targetRef);
  }

  /** Os endereços das junções com ficha em espera, da espera mais antiga. */
  private static Set<String> waitingRefs(List<RunToken> tokens) {
    Set<String> refs = new LinkedHashSet<>();
    for (RunToken token : tokens) {
      if (token.state() == RunToken.State.WAITING) {
        refs.add(token.ref());
      }
    }
    return refs;
  }

  /**
   * As outras fichas que ainda alcançam a junção. O alcance fica no nível de
   * cada ficha, então só as do nível da junção contam; a ficha de escopo vale
   * pelas de dentro do subprocesso, que só saem dele pela saída do bloco ou
   * pelas exceções presas a ele.
   */
  private static List<RunToken> blockersOf(RunLevel plan,
      List<RunToken> tokens, RunPlace join) {
    List<RunToken> blockers = new ArrayList<>();
    for (RunToken token : tokens) {
      if (token.ref().equals(join.ref())) {
        continue;
      }
      RunPlace from = RunPlace.locate(plan, token.ref());
      if (from != null && canReach(from, join.ref())) {
        blockers.add(token);
      }
    }
    return blockers;
  }

  private static boolean allWaiting(List<RunToken> tokens) {
    for (RunToken token : tokens) {
      if (token.state() != RunToken.State.WAITING) {
        return false;
      }
    }
    return true;
  }
}
