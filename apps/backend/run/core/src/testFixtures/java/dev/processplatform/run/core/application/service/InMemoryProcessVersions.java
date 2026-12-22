package dev.processplatform.run.core.application.service;

import java.util.HashMap;
import java.util.Map;

import dev.processplatform.run.core.domain.model.ProcessRef;
import dev.processplatform.run.core.domain.model.PublishedVersion;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.ProcessVersions;
import io.smallrye.mutiny.Uni;

/** As versões publicadas por workspace, como o {@code process} responderia. */
public class InMemoryProcessVersions implements ProcessVersions {

  private final Map<WorkspaceId, Map<ProcessRef, PublishedVersion>> published = new HashMap<>();

  public void publish(WorkspaceId workspace, PublishedVersion version) {
    published.computeIfAbsent(workspace, key -> new HashMap<>())
        .put(version.version(), version);
  }

  @Override
  public Uni<PublishedVersion> find(WorkspaceId workspace,
      ProcessRef version) {
    return Uni.createFrom().item(() -> published
        .getOrDefault(workspace, Map.of()).get(version));
  }
}
