package dev.processplatform.run.worker.adapters.in.engine;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.BooleanSupplier;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.process.document.GraphDocument;
import dev.processplatform.process.document.InvalidDocument;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.PublishedGraphs;
import dev.processplatform.process.graph.domain.model.RunLevel;
import dev.processplatform.process.graph.domain.model.Semantics;
import dev.processplatform.process.graph.domain.model.SubprocessCalls;
import dev.processplatform.process.graph.domain.model.VersionRef;

/**
 * Lê os documentos que a atividade carregou no plano da execução, com a lib
 * do documento do editor (a mesma do {@code process}) e o compilador do
 * interpretador. Leitura pura: roda dentro do workflow, igual no replay.
 */
final class RunDocuments {

  static final String VERSION_MISSING = "A versão publicada do processo não"
      + " foi encontrada.";
  private static final ObjectMapper JSON = new ObjectMapper();

  private RunDocuments() {
  }

  /**
   * O plano da execução, dos documentos que a atividade carregou; sem a
   * versão, recusa como a versão ilegível. O marcador da execução filha
   * ({@code childRunsOn}) só é consultado quando a versão pode ter filha,
   * para o histórico sem ela não ganhar o marcador.
   */
  static RunLevel planOfRun(VersionDocuments documents,
      BooleanSupplier childRunsOn) {
    if (documents.main() == null) {
      throw new InvalidVersion(VERSION_MISSING);
    }
    return planOf(documents,
        mayRunChildren(documents) && childRunsOn.getAsBoolean());
  }

  /**
   * O plano da versão, com as versões chamadas por subprocesso, na semântica
   * com que ela foi publicada; com {@code childRuns}, o subprocesso que chama
   * uma versão publicada espera a execução filha (ADR 0043). O bloco que
   * executa a atividade do catálogo (semântica 3, ADR 0044) tem como
   * formulário os campos da saída dela.
   */
  static RunLevel planOf(VersionDocuments documents, boolean childRuns) {
    Map<VersionRef, Graph> called = new LinkedHashMap<>();
    for (VersionDocuments.CalledVersion version : documents.called()) {
      called.put(new VersionRef(version.processId(), version.version()),
          graphOf(version.document()));
    }
    Graph main = graphOf(documents.main());
    Semantics semantics = Semantics.of(documents.semantics());
    PublishedGraphs published = PublishedGraphs.of(called);
    return childRuns
        ? RunLevel.withChildRuns(main, published, semantics,
            ActivityCatalog.BUILT_IN)
        : RunLevel.of(main, published, semantics, ActivityCatalog.BUILT_IN);
  }

  /**
   * A versão pode iniciar execução filha: é de uma semântica que a tem e o
   * desenho chama alguma versão publicada (ADR 0043).
   */
  static boolean mayRunChildren(VersionDocuments documents) {
    boolean semantics = Semantics.of(documents.semantics())
        .subprocessRunsAsChild();
    return semantics
        && !SubprocessCalls.calledIn(graphOf(documents.main())).isEmpty();
  }

  /** O grafo do documento; o documento quebrado recusa com a mensagem. */
  static Graph graphOf(String document) {
    try {
      return GraphDocument.read(JSON.readTree(document)).graph();
    } catch (JsonProcessingException unreadable) {
      throw new InvalidVersion("O documento da versão não é JSON.");
    } catch (InvalidDocument invalid) {
      throw new InvalidVersion(invalid.getMessage());
    }
  }

  /** O documento da versão não serve para executar. */
  static final class InvalidVersion extends RuntimeException {

    private static final long serialVersionUID = 1L;

    InvalidVersion(String message) {
      super(message);
    }
  }
}
