package dev.processplatform.process.core.domain.model;

import java.util.Objects;
import java.util.Optional;

import dev.processplatform.process.core.ProcessError;
import dev.processplatform.process.graph.domain.model.CalledProcess;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.PublishedGraphs;
import dev.processplatform.process.graph.domain.model.SubprocessCalls;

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

  static final String UNREADABLE = "Não foi possível ler essa versão do "
      + "processo.";
  static final String TOO_DEEP = "Essa versão já tem "
      + SubprocessCalls.MAX_DEPTH
      + " níveis de subprocesso; escolha uma mais simples.";

  public SubprocessCall {
    Objects.requireNonNull(called, "called");
    Objects.requireNonNull(process, "process");
  }

  /**
   * O que o nó recebe ao chamar a versão: a referência e a cópia do desenho
   * principal dela, sem raias. Recusa com {@code invalid_input} a versão que
   * não existe e a que já tem {@value SubprocessCalls#MAX_DEPTH} níveis de
   * subprocesso.
   */
  public static SubprocessCall of(CalledProcess called,
      PublishedGraphs published) {
    Optional<Graph> version = published.find(called.ref());
    if (version.isEmpty()) {
      throw ProcessError.invalidInput(UNREADABLE);
    }
    Graph copy = Graph.of(version.get().nodes(), version.get().edges());
    if (SubprocessCalls.depthOf(copy) >= SubprocessCalls.MAX_DEPTH) {
      throw ProcessError.invalidInput(TOO_DEEP);
    }
    return new SubprocessCall(called, copy);
  }
}
