import {
  CButton,
  CModal,
  CModalBody,
  CModalFooter,
  CModalHeader,
  CModalTitle,
} from '@coreui/react';
import { useId, useMemo } from 'react';
import type { ProcessDocumentPayload } from '@/shared/api/process-contract';
import type {
  SimulationInput,
  SimulationIssue,
} from '@/shared/api/process-simulation-contract';
import { processStarts } from '@/shared/process/process-starts';
import { payloadOfText } from './document-payload';
import type { ProposalUnderTest } from './expectations/expectations-context';
import { ExpectationsSection } from './expectations/expectations-section';
import { type Declarations, EMPTY_DECLARATIONS } from './model/declarations';
import type { ProcessDocument } from './model/document';
import { serializeDocument } from './model/draft';
import { simulationChoices } from './model/simulation-choices';
import { SimulationRun } from './simulation-run';
import { SimulationSamples } from './simulation-samples';
import { SimulationStartForm } from './simulation-start-form';
import type { SampleSetService } from './use-sample-sets';
import {
  type ProcessSimulator,
  type SimulationState,
  useSimulation,
} from './use-simulation';
import { useStartChoice } from './use-start-choice';

/** O ensaio ainda não tem tela para dados de exemplo: o que a pessoa preenche em cada etapa vai na resposta dela. */
const NO_EXAMPLE_DATA: SimulationInput = {};

const NO_DOCUMENT: ProcessDocumentPayload = {};

interface NotStartedProps {
  readonly issues: readonly SimulationIssue[];
}

/** O desenho não começa (sem Início, por exemplo): o serviço diz o motivo. */
function NotStarted({ issues }: Readonly<NotStartedProps>) {
  return (
    <div role="alert" className="alert alert-warning small py-2 mb-0">
      {issues.map((issue) => (
        <p key={`${issue.code}:${issue.message}`} className="mb-0">
          {issue.message}
        </p>
      ))}
    </div>
  );
}

interface SimulationProgressProps {
  readonly documentText: string;
  readonly declarations: Declarations | undefined;
  readonly simulation: SimulationState;
}

/** O que o serviço respondeu e as ações nas etapas. */
function SimulationProgress({
  documentText,
  declarations,
  simulation,
}: Readonly<SimulationProgressProps>) {
  const { result, busy, refusal, failure } = simulation;
  return (
    <>
      {refusal ? (
        <div role="alert" className="alert alert-warning small py-2 mb-0">
          {refusal}
        </div>
      ) : null}
      {failure ? (
        <div role="alert" className="alert alert-danger small py-2 mb-0">
          <p className="mb-2">{failure}</p>
          <CButton
            color="primary"
            variant="outline"
            size="sm"
            type="button"
            onClick={simulation.retry}
          >
            Tentar de novo
          </CButton>
        </div>
      ) : null}
      {result === null && busy ? (
        <output className="d-block small text-body-secondary">
          Preparando a simulação…
        </output>
      ) : null}
      {result?.status === 'not-started' ? (
        <NotStarted issues={result.issues} />
      ) : null}
      {result && result.status !== 'not-started' ? (
        <SimulationRun
          documentText={documentText}
          declarations={declarations}
          result={result}
          busy={busy}
          onAct={simulation.act}
          onDeliver={simulation.deliver}
        />
      ) : null}
    </>
  );
}

export interface SimulationDialogProps {
  readonly document: ProcessDocument;
  readonly simulator: ProcessSimulator;
  /** Os conjuntos de exemplo do processo; sem eles, a janela só simula. */
  readonly samples?: SampleSetService;
  /** A proposta a comparar com o desenho de agora, antes de aplicar. */
  readonly proposal?: ProposalUnderTest;
  readonly onClose: () => void;
}

interface DialogFooterProps {
  /** Sem ele, não há percurso para recomeçar. */
  readonly onRestart?: () => void;
  readonly onClose: () => void;
}

function DialogFooter({ onRestart, onClose }: Readonly<DialogFooterProps>) {
  return (
    <CModalFooter>
      {onRestart === undefined ? null : (
        <CButton
          color="secondary"
          variant="outline"
          type="button"
          onClick={onRestart}
        >
          Recomeçar
        </CButton>
      )}
      <CButton color="secondary" type="button" onClick={onClose}>
        Fechar
      </CButton>
    </CModalFooter>
  );
}

/**
 * Ensaio do processo desenhado: o serviço interpreta o desenho como está agora, etapa a etapa, sem gravar nada. A
 * pessoa escolhe por onde começar quando há mais de um jeito, preenche os campos, escolhe os caminhos e aciona
 * exceções, e o diagrama mostra o caminho percorrido.
 */
export function SimulationDialog({
  document,
  simulator,
  samples,
  proposal,
  onClose,
}: Readonly<SimulationDialogProps>) {
  const titleId = useId();
  const documentText = useMemo(() => serializeDocument(document), [document]);
  const payload = useMemo(
    () => payloadOfText(documentText) ?? NO_DOCUMENT,
    [documentText],
  );
  const choices = useMemo(
    () => simulationChoices(processStarts(payload)),
    [payload],
  );
  const startChoice = useStartChoice(choices);
  const simulation = useSimulation({
    simulator,
    document: payload,
    input: NO_EXAMPLE_DATA,
    choosesStart: choices.length > 0,
  });
  function restart() {
    startChoice.reset();
    simulation.restart();
  }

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
          informa o resultado de cada uma.
        </p>
        {samples === undefined ? null : (
          <SimulationSamples
            service={samples}
            document={document}
            simulation={simulation}
          />
        )}
        {simulation.choosing ? (
          <SimulationStartForm
            choices={choices}
            choice={startChoice}
            declarations={document.declarations ?? EMPTY_DECLARATIONS}
            onStart={simulation.begin}
          />
        ) : (
          <SimulationProgress
            documentText={documentText}
            declarations={document.declarations}
            simulation={simulation}
          />
        )}
        <ExpectationsSection
          document={document}
          simulator={simulator}
          proposal={proposal}
        />
      </CModalBody>
      <DialogFooter
        onRestart={simulation.choosing ? undefined : restart}
        onClose={onClose}
      />
    </CModal>
  );
}
