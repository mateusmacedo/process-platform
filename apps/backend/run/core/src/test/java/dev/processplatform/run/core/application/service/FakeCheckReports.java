package dev.processplatform.run.core.application.service;

import java.util.ArrayList;
import java.util.List;

import dev.processplatform.run.core.domain.model.IncidentId;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.CheckReports;

/** Guarda, na ordem, o que a resolução informou da conferência. */
final class FakeCheckReports implements CheckReports {

  private final List<String> lines = new ArrayList<>();

  @Override
  public void refused(WorkspaceId workspace, RunId run, IncidentId incident,
      int fields) {
    lines.add("refused " + run.value() + " " + incident.value() + " "
        + fields);
  }

  @Override
  public void overridden(WorkspaceId workspace, RunId run,
      IncidentId incident, int fields) {
    lines.add("overridden " + run.value() + " " + incident.value() + " "
        + fields);
  }

  List<String> lines() {
    return List.copyOf(lines);
  }
}
