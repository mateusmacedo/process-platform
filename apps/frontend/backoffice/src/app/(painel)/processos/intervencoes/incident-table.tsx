import { CButton } from '@coreui/react';

import {
  type IncidentData,
  incidentKeyOf,
} from '@/shared/api/run-incident-contract';
import { incidentCauseText } from '@/shared/process/incident-text';
import { ProcessMoment } from '@/shared/process/process-moment';
import { runDiagramHref } from '@/shared/process/run-links';
import { StepInstanceLine } from '@/shared/process/step-instance-line';
import { PanelLink } from '@/shared/ui/panel-link';

import type { CardSubjects } from '../use-card-subjects';

interface IncidentCardProps {
  readonly incident: IncidentData;
  readonly subjects: CardSubjects;
}

/** O cartão do incidente: o link que o abre no quadro, ou por que ele não aparece. */
function IncidentCard({ incident, subjects }: Readonly<IncidentCardProps>) {
  const card = subjects.card(incident.cardId);
  if (card === undefined) {
    return <span className="text-body-secondary">Carregando…</span>;
  }
  if (card === null) {
    return <span className="text-body-secondary">Cartão indisponível</span>;
  }
  return <PanelLink href={card.href}>{card.label}</PanelLink>;
}

export interface IncidentTableProps {
  readonly incidents: readonly IncidentData[];
  readonly subjects: CardSubjects;
  /** Abre a janela de resolver; sem ele (sem `executions:manage`), a tabela só mostra. */
  readonly onResolve?: (incident: IncidentData) => void;
}

/** Tabela das intervenções abertas, uma por linha, com a etapa, a causa, desde quando, o cartão e a execução. */
export function IncidentTable({
  incidents,
  subjects,
  onResolve,
}: Readonly<IncidentTableProps>) {
  return (
    <div className="table-responsive">
      <table className="table table-hover align-middle mb-0">
        <caption className="visually-hidden">Intervenções abertas</caption>
        <thead>
          <tr>
            <th scope="col">Etapa</th>
            <th scope="col">Causa</th>
            <th scope="col">Aberta em</th>
            <th scope="col">Cartão</th>
            <th scope="col">Execução</th>
            <th scope="col">
              <span className="visually-hidden">Ações</span>
            </th>
          </tr>
        </thead>
        <tbody>
          {incidents.map((incident) => (
            <tr key={incidentKeyOf(incident)}>
              <td>
                {incident.stepName}
                <StepInstanceLine instance={incident.repetition} />
              </td>
              <td>{incidentCauseText(incident)}</td>
              <td>
                <ProcessMoment at={incident.openedAt} />
              </td>
              <td>
                <IncidentCard incident={incident} subjects={subjects} />
              </td>
              <td>
                <PanelLink
                  href={runDiagramHref(incident.runId)}
                  aria-label={`Ver o diagrama da execução de ${incident.stepName}`}
                >
                  Ver execução
                </PanelLink>
              </td>
              <td>
                {onResolve && incident.allowedResolutions.length > 0 ? (
                  <CButton
                    size="sm"
                    color="primary"
                    variant="outline"
                    aria-label={`Resolver a intervenção de ${incident.stepName}`}
                    onClick={() => onResolve(incident)}
                  >
                    Resolver
                  </CButton>
                ) : null}
              </td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}
