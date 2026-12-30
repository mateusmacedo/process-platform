package dev.processplatform.run.core.domain.port.out;

import dev.processplatform.run.core.domain.model.IncidentId;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.WorkspaceId;

/**
 * O que a conferência de um incidente faz com um campo barrado, para quem opera
 * ver.
 *
 * <p>
 * INVARIANT: só ids e a quantidade de campos, nunca o valor, a justificativa
 * nem a pessoa.
 */
public interface CheckReports {

  CheckReports NONE = new CheckReports() {
    @Override
    public void refused(WorkspaceId workspace, RunId run, IncidentId incident,
        int fields) {
    }

    @Override
    public void overridden(WorkspaceId workspace, RunId run,
        IncidentId incident, int fields) {
    }
  };

  void refused(WorkspaceId workspace, RunId run, IncidentId incident,
      int fields);

  void overridden(WorkspaceId workspace, RunId run, IncidentId incident,
      int fields);
}
