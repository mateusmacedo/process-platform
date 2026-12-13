import Link from 'next/link';

import type { RunActivation, RunData } from '@/shared/api/run-contract';
import type { IncidentData } from '@/shared/api/run-incident-contract';

import { INCIDENT_CAUSE_TEXT } from './incident-text';
import { INCIDENTS_HREF } from './run-links';

/** A etapa que parou e espera uma pessoa resolver, com o incidente quando a tela já o leu. */
export interface IncidentWait {
  readonly activation: RunActivation;
  readonly incident?: IncidentData;
}

/** As etapas da execução que esperam uma pessoa resolver um incidente. */
export function incidentActivations(run: RunData): RunActivation[] {
  return run.activations.filter((item) => item.waiting === 'incident');
}

function incidentOf(
  activation: RunActivation,
  incidents: readonly IncidentData[],
): IncidentData | undefined {
  return incidents.find(
    (incident) =>
      incident.incidentId === activation.incidentId ||
      (activation.activationId !== '' &&
        incident.activationId === activation.activationId),
  );
}

/**
 * A espera da etapa em incidente, com o incidente lido dela quando há. O `incidentId` se repete entre execuções, então
 * `incidents` são os da execução da ativação.
 */
export function incidentWaitOf(
  activation: RunActivation,
  incidents: readonly IncidentData[],
): IncidentWait {
  return { activation, incident: incidentOf(activation, incidents) };
}

/** A espera de cada etapa em incidente da execução. */
export function incidentWaitsOf(
  run: RunData,
  incidents: readonly IncidentData[],
): IncidentWait[] {
  const ofRun = incidents.filter((incident) => incident.runId === run.runId);
  return incidentActivations(run).map((activation) =>
    incidentWaitOf(activation, ofRun),
  );
}

/** O que a etapa em incidente espera, em uma frase, com a causa quando o incidente foi lido. */
export function incidentWaitText(wait: IncidentWait): string {
  const base = 'Parou e espera uma pessoa resolver a intervenção.';
  return wait.incident === undefined
    ? base
    : `${base} ${INCIDENT_CAUSE_TEXT[wait.incident.cause]}`;
}

export interface IncidentWaitFactsProps {
  readonly wait: IncidentWait;
  readonly className?: string;
}

/** O que a etapa parada espera e o caminho para a tela que a resolve. */
export function IncidentWaitFacts({
  wait,
  className,
}: Readonly<IncidentWaitFactsProps>) {
  return (
    <p className={className}>
      {incidentWaitText(wait)}{' '}
      <Link href={INCIDENTS_HREF}>Abrir as intervenções</Link>
    </p>
  );
}
