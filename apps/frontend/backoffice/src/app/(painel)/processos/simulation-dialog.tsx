import {
  CButton,
  CModal,
  CModalBody,
  CModalFooter,
  CModalHeader,
  CModalTitle,
} from '@coreui/react';
import { ReactFlowProvider } from '@xyflow/react';
import { useId, useState } from 'react';

import { celExpressions } from '@/shared/process/cel-expressions';
import { advance, type RunAction, startRun } from '@/shared/process/engine';
import { activeSteps } from '@/shared/process/engine-active';
import { stepStates } from '@/shared/process/engine-states';
import type { ProcessPlan } from '@/shared/process/plan';
import type { ProcessRun } from '@/shared/process/run';

import type { ProcessDocument } from './model/document';
import { serializeDocument } from './model/draft';
import { compilePlan } from './model/plan-compile';
import { SimulationStep } from './simulation-step';
import { ProcessRunViewer } from './viewer/process-run-viewer';

/** Nome da execução de ensaio; ela nunca é gravada. */
const SIMULATION_NAME = 'Simulação';

interface Simulation {
  readonly plan: ProcessPlan;
  readonly run: ProcessRun | null;
  /** Por que o motor recusou a última ação, ou o início. */
  readonly refusal: string | null;
}

/** Começa uma simulação do desenho: compila e põe a ficha no Início, como a publicação e o card fariam. */
function beginSimulation(document: ProcessDocument): Simulation {
  const plan = compilePlan(document);
  const started = startRun({
    definitionId: 'simulation',
    version: 0,
    name: SIMULATION_NAME,
    plan,
    at: new Date().toISOString(),
    expressions: celExpressions,
  });
  return started.ok
    ? { plan, run: started.run, refusal: null }
    : { plan, run: null, refusal: started.refusal.message };
}

function statusText(run: ProcessRun): string {
  if (run.status === 'completed') {
    return run.outcome
      ? `Fim do processo: ${run.outcome.label}.`
      : 'Fim do processo.';
  }
  return 'Simulação em andamento: aja nas etapas ao lado.';
}

export interface SimulationDialogProps {
  readonly document: ProcessDocument;
  readonly onClose: () => void;
}

/**
 * Ensaio do processo desenhado: o motor de verdade, no navegador, sem gravar nada. A pessoa preenche os campos, escolhe
 * os caminhos e aciona exceções etapa por etapa, e o diagrama mostra o caminho percorrido.
 */
export function SimulationDialog({
  document,
  onClose,
}: Readonly<SimulationDialogProps>) {
  const titleId = useId();
  const [simulation, setSimulation] = useState(() => beginSimulation(document));
  const { plan, run, refusal } = simulation;

  function act(action: RunAction) {
    if (!run) {
      return;
    }
    const result = advance({
      plan,
      run,
      action,
      at: new Date().toISOString(),
      expressions: celExpressions,
    });
    setSimulation(
      result.ok
        ? { plan, run: result.run, refusal: null }
        : { ...simulation, refusal: result.refusal.message },
    );
  }

  const active = run
    ? activeSteps({ plan, run }).filter((step) => step.state !== 'scope')
    : [];
  const states = run ? stepStates({ plan, run }) : null;

  return (
    <CModal
      visible
      size="xl"
      fullscreen="lg"
      aria-labelledby={titleId}
      onClose={onClose}
    >
      <CModalHeader>
        <CModalTitle id={titleId}>Simular o processo</CModalTitle>
      </CModalHeader>
      <CModalBody className="d-grid gap-3">
        <p className="small text-body-secondary mb-0">
          A simulação roda o desenho como ele está agora, sem gravar nada e sem
          card. As tarefas automatizadas e as mensagens não executam: você
          conclui cada uma como faria no card.
        </p>
        {refusal ? (
          <div role="alert" className="alert alert-warning small py-2 mb-0">
            {refusal}
          </div>
        ) : null}
        {run && states ? (
          <div className="process-simulation">
            <div className="process-simulation__diagram">
              {/* WHY: aberta no editor, a simulação ficaria no provedor do canvas dele; ao fechar, levaria os blocos junto. */}
              <ReactFlowProvider>
                <ProcessRunViewer
                  documentText={serializeDocument(document)}
                  states={states.states}
                  takenExits={states.takenExits}
                />
              </ReactFlowProvider>
            </div>
            <div className="process-simulation__steps d-grid gap-2 align-content-start">
              <p role="status" className="small fw-semibold mb-0">
                {statusText(run)}
              </p>
              {active.length > 0 ? (
                <ul
                  className="list-unstyled d-grid gap-2 mb-0"
                  aria-label="Etapas ativas"
                >
                  {active.map((step) => (
                    <SimulationStep
                      key={step.token.id}
                      active={step}
                      onAct={act}
                    />
                  ))}
                </ul>
              ) : null}
            </div>
          </div>
        ) : null}
      </CModalBody>
      <CModalFooter>
        <CButton
          color="secondary"
          variant="outline"
          type="button"
          onClick={() => setSimulation(beginSimulation(document))}
        >
          Recomeçar
        </CButton>
        <CButton color="secondary" type="button" onClick={onClose}>
          Fechar
        </CButton>
      </CModalFooter>
    </CModal>
  );
}
