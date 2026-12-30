'use client';

import { CFormLabel, CFormSelect } from '@coreui/react';
import { useId, useState } from 'react';
import { useFormGuard } from '@/core/session/use-form-guard';
import type {
  AutomationData,
  AutomationRunResultData,
} from '@/shared/api/automation-contract';
import type { BoardDetails } from '@/shared/api/board-contract';
import { boardErrorMessage } from '@/shared/api/board-errors';
import { usePanelApi } from '@/shared/api/panel-api-context';
import { CheckField } from '@/shared/ui/check-field';
import { ConfirmModal } from '@/shared/ui/confirm-modal';
import { ACTION_LABELS } from './automation-action-row';
import type { ActionType } from './automation-draft';
import { TRIGGER_VERSION } from './automation-draft';
import {
  NO_SAMPLE_EXTRAS,
  type SampleExtras,
  sampleCardExtras,
  sampleEventExtras,
} from './automation-test-sample';
import { SampleExtrasFields } from './automation-test-sample-fields';

const SAMPLE_CARD_ID = 'cartao-de-exemplo';
const SAMPLE_PARENT_ID = 'cartao-pai-de-exemplo';

export interface AutomationTestDialogProps {
  readonly workspaceId: string;
  readonly boardId: string;
  readonly board: BoardDetails;
  readonly automation: AutomationData;
  readonly onClose: () => void;
}

function resultTitle(result: AutomationRunResultData): string {
  return result.wouldRun
    ? 'A automação rodaria com este evento.'
    : 'A automação não rodaria com este evento.';
}

function planKindLabel(kind: string): string {
  return ACTION_LABELS[kind as ActionType] ?? kind;
}

interface TestResultProps {
  readonly result: AutomationRunResultData;
}

function TestResult({ result }: Readonly<TestResultProps>) {
  return (
    <div className="alert alert-info mt-3 mb-0">
      <output className="d-block">
        <strong>{resultTitle(result)}</strong>
        {result.reason !== null && (
          <span className="d-block">{result.reason}</span>
        )}
      </output>
      {result.plan.length > 0 && (
        <ol className="mb-0 mt-2">
          {result.plan.map((step) => (
            <li key={step.index}>{planKindLabel(step.kind)}</li>
          ))}
        </ol>
      )}
      <div className="small mt-2">Nada foi gravado no quadro.</div>
    </div>
  );
}

/**
 * O teste a seco: um evento de exemplo passa pela automação e mostra se ela rodaria e o que faria. Nada é gravado; o
 * cartão de exemplo tem a coluna escolhida e, se a pessoa marcar, um cartão pai.
 */
export function AutomationTestDialog(
  props: Readonly<AutomationTestDialogProps>,
) {
  const { workspaceId, boardId, board, automation, onClose } = props;
  const { automations: api } = usePanelApi();
  const columnId = useId();
  const parentId = useId();
  const [column, setColumn] = useState(board.columns[0]?.id ?? '');
  const [hasParent, setHasParent] = useState(false);
  const [idempotencyKey] = useState(() => crypto.randomUUID());
  const [running, setRunning] = useState(false);
  const [result, setResult] = useState<AutomationRunResultData | null>(null);
  const [extras, setExtras] = useState<SampleExtras>(NO_SAMPLE_EXTRAS);
  useFormGuard({ value: [column, hasParent, extras] });
  const [failure, setFailure] = useState<string | null>(null);

  const run = async () => {
    setRunning(true);
    setFailure(null);
    const response = await api.testAutomation({
      workspaceId,
      boardId,
      automationId: automation.id,
      idempotencyKey,
      test: {
        type: automation.trigger.type ?? '',
        version: automation.trigger.version ?? TRIGGER_VERSION,
        card: {
          id: SAMPLE_CARD_ID,
          column,
          assignee: '',
          parent: hasParent ? SAMPLE_PARENT_ID : '',
          due: '',
          labels: [],
          fields: {},
          ...sampleCardExtras(extras),
        },
        ...sampleEventExtras(extras),
      },
    });
    setRunning(false);
    if (!response.ok) {
      setResult(null);
      setFailure(boardErrorMessage(response.error));
      return;
    }
    setResult(response.value);
  };

  return (
    <ConfirmModal
      busy={running}
      confirmLabel="Testar a seco"
      onCancel={onClose}
      onConfirm={run}
      title={`Testar "${automation.name}"`}
      visible
    >
      <div className="mb-3">
        <CFormLabel htmlFor={columnId}>Coluna do cartão de exemplo</CFormLabel>
        <CFormSelect
          id={columnId}
          onChange={(event) => setColumn(event.target.value)}
          value={column}
        >
          {board.columns.map((item) => (
            <option key={item.id} value={item.id}>
              {item.name}
            </option>
          ))}
        </CFormSelect>
      </div>
      <CheckField
        checked={hasParent}
        id={parentId}
        label="O cartão de exemplo tem cartão pai"
        onChange={setHasParent}
      />
      <SampleExtrasFields onChange={setExtras} values={extras} />
      {failure !== null && (
        <div className="alert alert-danger mt-3 mb-0" role="alert">
          {failure}
        </div>
      )}
      {result !== null && <TestResult result={result} />}
    </ConfirmModal>
  );
}
