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
import { payloadOfText } from './document-payload';
import type { ProcessDocument } from './model/document';
import { serializeDocument } from './model/draft';
import { SimulationRun } from './simulation-run';
import { type ProcessSimulator, useSimulation } from './use-simulation';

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

export interface SimulationDialogProps {
  readonly document: ProcessDocument;
  readonly simulator: ProcessSimulator;
  readonly onClose: () => void;
}

/**
 * Ensaio do processo desenhado: o serviço interpreta o desenho como está agora, etapa a etapa, sem gravar nada. A
 * pessoa preenche os campos, escolhe os caminhos e aciona exceções, e o diagrama mostra o caminho percorrido.
 */
export function SimulationDialog({
  document,
  simulator,
  onClose,
}: Readonly<SimulationDialogProps>) {
  const titleId = useId();
  const documentText = useMemo(() => serializeDocument(document), [document]);
  const payload = useMemo(
    () => payloadOfText(documentText) ?? NO_DOCUMENT,
    [documentText],
  );
  const simulation = useSimulation({
    simulator,
    document: payload,
    input: NO_EXAMPLE_DATA,
  });
  const { result, busy, refusal, failure } = simulation;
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
            declarations={document.declarations}
            result={result}
            busy={busy}
            onAct={simulation.act}
            onDeliver={simulation.deliver}
          />
        ) : null}
      </CModalBody>
      <CModalFooter>
        <CButton
          color="secondary"
          variant="outline"
          type="button"
          onClick={simulation.restart}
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
