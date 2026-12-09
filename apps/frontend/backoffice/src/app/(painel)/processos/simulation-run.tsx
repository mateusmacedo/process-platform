import { ReactFlowProvider } from '@xyflow/react';
import { useMemo } from 'react';
import type { ProcessDocumentPayload } from '@/shared/api/process-contract';
import type {
  SimulationAnswer,
  SimulationResult,
} from '@/shared/api/process-simulation-contract';
import { payloadOfText } from './document-payload';
import { SimulationStep } from './simulation-step';
import { simulationStepDetails } from './simulation-step-details';
import { SimulationTrail } from './simulation-trail';
import { planOfDocument } from './version-plan';
import { ProcessRunViewer } from './viewer/process-run-viewer';

const NO_DOCUMENT: ProcessDocumentPayload = {};

function statusText(result: SimulationResult): string {
  if (result.status === 'completed') {
    return result.outcome
      ? `Fim do processo: ${result.outcome.label}.`
      : 'Fim do processo.';
  }
  return 'Simulação em andamento: aja nas etapas ao lado.';
}

export interface SimulationRunProps {
  /** O desenho em edição, no texto em que o editor o grava. */
  readonly documentText: string;
  readonly result: SimulationResult;
  readonly busy: boolean;
  readonly onAct: (answer: SimulationAnswer) => void;
}

/**
 * Onde a simulação está: o diagrama com o caminho percorrido, o estado, as etapas abertas com as ações, os problemas
 * por etapa e a trilha.
 *
 * WHY: aberta no editor, a simulação ficaria no provedor do canvas dele; ao fechar, levaria os blocos junto.
 */
export function SimulationRun({
  documentText,
  result,
  busy,
  onAct,
}: Readonly<SimulationRunProps>) {
  const plan = useMemo(
    () => planOfDocument(payloadOfText(documentText) ?? NO_DOCUMENT),
    [documentText],
  );
  const details = useMemo(
    () => (plan === null ? undefined : simulationStepDetails({ plan, result })),
    [plan, result],
  );
  const open = result.open.filter((step) => step.state !== 'scope');
  const problems = result.issues.filter((issue) => issue.answer === null);
  return (
    <div className="process-simulation">
      <div className="process-simulation__diagram">
        <ReactFlowProvider>
          <ProcessRunViewer
            documentText={documentText}
            states={result.states}
            takenExits={result.takenExits}
            details={details}
          />
        </ReactFlowProvider>
      </div>
      <div className="process-simulation__steps d-grid gap-2 align-content-start">
        <output className="d-block small fw-semibold">
          {statusText(result)}
        </output>
        {open.length > 0 ? (
          <ul
            className="list-unstyled d-grid gap-2 mb-0"
            aria-label="Etapas ativas"
            aria-busy={busy}
          >
            {open.map((step) => (
              <SimulationStep
                key={step.token}
                open={step}
                busy={busy}
                onAct={onAct}
              />
            ))}
          </ul>
        ) : null}
        {problems.length > 0 ? (
          <ul
            className="alert alert-warning small py-2 mb-0 ps-4"
            aria-label="Problemas da simulação"
          >
            {problems.map((problem) => (
              <li key={`${problem.code}:${problem.nodeId}:${problem.message}`}>
                {problem.message}
              </li>
            ))}
          </ul>
        ) : null}
        <SimulationTrail trail={result.trail} />
      </div>
    </div>
  );
}
