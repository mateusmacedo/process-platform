'use client';

import { CButton, CFormTextarea } from '@coreui/react';
import { useId, useRef, useState } from 'react';
import { usePanelApi } from '@/shared/api/panel-api-context';
import type { RunApi, RunIntervention } from '@/shared/api/run-api';
import type { RunData } from '@/shared/api/run-contract';
import { runErrorMessage } from '@/shared/api/run-errors';
import { ConfirmModal } from '@/shared/ui/confirm-modal';

type InterventionKind = 'cancel' | 'pause' | 'resume';

const DONE_TEXT: Readonly<Record<InterventionKind, string>> = {
  cancel: 'Cancelamento pedido. O processo encerra em instantes.',
  pause: 'Pausa pedida. As etapas param de aceitar decisão em instantes.',
  resume: 'Retomada pedida. As etapas voltam a aceitar decisão em instantes.',
};

function sendOf(
  api: RunApi,
  kind: InterventionKind,
): (intervention: RunIntervention) => ReturnType<RunApi['cancelRun']> {
  if (kind === 'cancel') {
    return api.cancelRun;
  }
  return kind === 'pause' ? api.pauseRun : api.resumeRun;
}

export interface RunControlsProps {
  readonly run: RunData;
  readonly workspaceId: string;
  /** O serviço aceitou o pedido; a seção lê de novo e avisa com `text`. */
  readonly onChanged: (text: string) => void;
}

/**
 * Pausar, retomar e cancelar a execução pelo serviço `run`, para quem tem `executions:manage`. O cancelamento pede
 * confirmação e aceita um motivo; cada pedido leva a chave da intenção, repetida se a pessoa tentar de novo.
 */
export function RunControls({
  run,
  workspaceId,
  onChanged,
}: Readonly<RunControlsProps>) {
  const { runs: api } = usePanelApi();
  const reasonId = useId();
  const intentKey = useRef<string | null>(null);
  const [busy, setBusy] = useState(false);
  const [problem, setProblem] = useState<string | null>(null);
  const [cancelling, setCancelling] = useState(false);
  const [reason, setReason] = useState('');

  async function intervene(kind: InterventionKind) {
    intentKey.current ??= crypto.randomUUID();
    setBusy(true);
    setProblem(null);
    const send = sendOf(api, kind);
    const result = await send({
      workspaceId,
      runId: run.runId,
      idempotencyKey: intentKey.current,
      reason: kind === 'cancel' ? reason : undefined,
    });
    setBusy(false);
    if (!result.ok) {
      setProblem(runErrorMessage(result.error));
      return;
    }
    intentKey.current = null;
    setCancelling(false);
    setReason('');
    onChanged(DONE_TEXT[kind]);
  }

  const pending = run.pending !== null;
  const paused = run.lifecycle === 'paused';
  return (
    <div className="d-grid gap-2">
      <div className="d-flex flex-wrap gap-2">
        {paused ? (
          <CButton
            size="sm"
            color="secondary"
            variant="outline"
            disabled={busy || pending}
            onClick={() => void intervene('resume')}
          >
            Retomar processo
          </CButton>
        ) : (
          <CButton
            size="sm"
            color="secondary"
            variant="outline"
            disabled={busy || pending}
            onClick={() => void intervene('pause')}
          >
            Pausar processo
          </CButton>
        )}
        <CButton
          size="sm"
          color="danger"
          variant="outline"
          disabled={busy}
          onClick={() => {
            intentKey.current = null;
            setProblem(null);
            setCancelling(true);
          }}
        >
          Cancelar processo
        </CButton>
      </div>
      {problem && !cancelling ? (
        <p role="alert" className="small text-danger mb-0">
          {problem}
        </p>
      ) : null}
      <ConfirmModal
        visible={cancelling}
        title={`Cancelar o processo ${run.processName ?? ''}`.trim()}
        confirmLabel="Cancelar processo"
        cancelLabel="Manter o processo"
        confirmColor="danger"
        busy={busy}
        onConfirm={() => intervene('cancel')}
        onCancel={() => setCancelling(false)}
      >
        <div className="d-grid gap-2">
          <p className="mb-0">
            A execução é encerrada como cancelada, e as etapas que esperavam uma
            pessoa ficam sem decisão. A linha do tempo da execução continua
            disponível.
          </p>
          <CFormTextarea
            id={reasonId}
            label="Motivo (opcional)"
            rows={2}
            maxLength={500}
            value={reason}
            onChange={(event) => setReason(event.target.value)}
          />
          {problem ? (
            <p role="alert" className="small text-danger mb-0">
              {problem}
            </p>
          ) : null}
        </div>
      </ConfirmModal>
    </div>
  );
}
