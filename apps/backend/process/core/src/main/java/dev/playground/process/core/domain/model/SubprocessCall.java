package dev.playground.process.core.domain.model;

import dev.playground.process.core.ProcessError;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Um subprocesso que chama a versão publicada de outro processo
 * ({@code subprocess-call.ts}): o nó guarda a referência
 * ({@link NodeField#CALLED}) e a cópia congelada do desenho principal da
 * versão ({@link NodeField#PROCESS}).
 *
 * <p>
 * WHY: copiar na escolha faz o rascunho trazer o desenho de dentro, então
 * publicar, comparar, simular e executar seguem iguais ao subprocesso
 * embutido; e não há ciclo, porque a versão copiada já está publicada e não
 * muda.
 */
public record SubprocessCall(CalledProcess called, Graph process) {

  /** Quantos níveis de subprocesso a cópia pode ter. */
  public static final int MAX_DEPTH = 5;

  static final String UNREADABLE = "Não foi possível ler essa versão do "
      + "processo.";
  static final String TOO_DEEP = "Essa versão já tem " + MAX_DEPTH
      + " níveis de subprocesso; escolha uma mais simples.";

  public SubprocessCall {
    Objects.requireNonNull(called, "called");
    Objects.requireNonNull(process, "process");
  }

  /**
   * O que o nó recebe ao chamar a versão: a referência e a cópia do desenho
   * principal dela, sem raias. Recusa com {@code invalid_input} a versão que
   * não existe e a que já tem {@value #MAX_DEPTH} níveis de subprocesso.
   */
  public static SubprocessCall of(CalledProcess called,
      PublishedGraphs published) {
    Optional<Graph> version = published.find(called.ref());
    if (version.isEmpty()) {
      throw ProcessError.invalidInput(UNREADABLE);
    }
    Graph copy = Graph.of(version.get().nodes(), version.get().edges());
    if (depthOf(copy) >= MAX_DEPTH) {
      throw ProcessError.invalidInput(TOO_DEEP);
    }
    return new SubprocessCall(called, copy);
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
