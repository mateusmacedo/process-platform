package dev.processplatform.process.graph.domain.model;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * O que um desenho diz sobre os subprocessos que chama: a profundidade em que
 * eles se aninham e as versões que chamam, em qualquer nível. O compilador da
 * execução e a validação usam o mesmo limite.
 */
public final class SubprocessCalls {

  /** Quantos níveis de subprocesso a cópia pode ter. */
  public static final int MAX_DEPTH = 5;

  private SubprocessCalls() {
  }

  /**
   * Profundidade dos subprocessos dentro do desenho: 0 sem nenhum, 1 com
   * subprocesso que não tem outro dentro.
   */
  public static int depthOf(Graph graph) {
    int deepest = 0;
    for (Node node : graph.nodes()) {
      Graph inner = node.data().process();
      if (inner != null) {
        deepest = Math.max(deepest, 1 + depthOf(inner));
      }
    }
    return deepest;
  }

  /**
   * As versões que os subprocessos do desenho chamam, em qualquer nível, sem
   * repetição: o que o caso de uso lê antes de validar.
   */
  public static List<VersionRef> calledIn(Graph graph) {
    Set<VersionRef> refs = new LinkedHashSet<>();
    collectCalls(graph, refs);
    return new ArrayList<>(refs);
  }

  private static void collectCalls(Graph graph, Set<VersionRef> refs) {
    for (Node node : graph.nodes()) {
      CalledProcess called = node.data().called();
      if (called != null) {
        refs.add(called.ref());
      }
      Graph inner = node.data().process();
      if (inner != null) {
        collectCalls(inner, refs);
      }
    }
  }
}
