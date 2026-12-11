package dev.playground.run.worker.adapters.in.engine;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.playground.process.document.GraphDocument;
import dev.playground.process.document.InvalidDocument;
import dev.playground.process.graph.domain.model.Graph;
import dev.playground.process.graph.domain.model.PublishedGraphs;
import dev.playground.process.graph.domain.model.RunLevel;
import dev.playground.process.graph.domain.model.VersionRef;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Lê os documentos que a atividade carregou no plano da execução, com a lib
 * do documento do editor (a mesma do {@code process}) e o compilador do
 * interpretador. Leitura pura: roda dentro do workflow, igual no replay.
 */
final class RunDocuments {

  private static final ObjectMapper JSON = new ObjectMapper();

  private RunDocuments() {
  }

  /** O plano da versão, com as versões chamadas por subprocesso. */
  static RunLevel planOf(VersionDocuments documents) {
    Map<VersionRef, Graph> called = new LinkedHashMap<>();
    for (VersionDocuments.CalledVersion version : documents.called()) {
      called.put(new VersionRef(version.processId(), version.version()),
          graphOf(version.document()));
    }
    return RunLevel.of(graphOf(documents.main()), PublishedGraphs.of(called));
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
