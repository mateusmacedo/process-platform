package dev.processplatform.assistance.adapters.out.rest;

import jakarta.enterprise.context.ApplicationScoped;

import org.eclipse.microprofile.rest.client.inject.RestClient;

import dev.processplatform.process.document.GraphDocument;
import dev.processplatform.process.document.InvalidDocument;
import dev.processplatform.process.graph.domain.model.Graph;

import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import dev.processplatform.assistance.core.domain.port.out.ExplainedVersions;

import io.smallrye.mutiny.Uni;

/** Lê a versão publicada no {@code process}. */
@ApplicationScoped
public class ExplainedVersionsAdapter implements ExplainedVersions {

  private final ProcessClient client;
  private final ExplanationQueries queries;

  ExplainedVersionsAdapter(@RestClient ProcessClient client,
      ExplanationQueries queries) {
    this.client = client;
    this.queries = queries;
  }

  @Override
  public Uni<Graph> read(WorkspaceId workspace, String processId,
      int version) {
    return queries
        .askSource("process", caller -> client
            .version(caller, workspace.value(), processId, version)
            .map(ExplainedVersionsAdapter::graphOf));
  }

  private static Graph graphOf(ProcessClient.Version version) {
    try {
      return GraphDocument.read(version.document()).graph();
    } catch (InvalidDocument unreadable) {
      throw new IllegalStateException("Versão ilegível", unreadable);
    }
  }
}
