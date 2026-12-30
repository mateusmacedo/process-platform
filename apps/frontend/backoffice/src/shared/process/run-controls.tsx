'use client';

import { CButton, CFormTextarea } from '@coreui/react';
import { useId, useRef, useState } from 'react';
import { useFormGuard } from '@/core/session/use-form-guard';
import { usePanelApi } from '@/shared/api/panel-api-context';
import type { RunApi, RunIntervention } from '@/shared/api/run-api';
import type { RunData } from '@/shared/api/run-contract';
import { runErrorMessage } from '@/shared/api/run-errors';
import { ConfirmModal } from '@/shared/ui/confirm-modal';

type InterventionKind = 'cancel' | 'pause' | 'resume';

const DONE_TEXT: Readonly<Record<InterventionKind, string>> = {
  cancel:
    'Cancelamento pedido. O processo encerra quando as etapas a desfazer, se houver, terminarem.',
  pause:
    'Pausa pedida. A execução fica pausada quando as etapas em curso chegarem a um ponto seguro; até lá, as etapas não aceitam decisão.',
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

interface PauseToggleProps {
  readonly paused: boolean;
  readonly disabled: boolean;
  readonly onToggle: () => void;
}

/** "Retomar processo" quando a execução está pausada, e "Pausar processo" nos outros casos. */
function PauseToggle({
  paused,
  disabled,
  onToggle,
}: Readonly<PauseToggleProps>) {
  return (
    <CButton
      size="sm"
      color="secondary"
      variant="outline"
      disabled={disabled}
      onClick={onToggle}
    >
      {paused ? 'Retomar processo' : 'Pausar processo'}
    </CButton>
  );
}

export interface RunControlsProps {
  readonly run: RunData;
  readonly workspaceId: string;
  /** O serviço aceitou o pedido; a seção lê de novo e avisa com `text`. */
  readonly onChanged: (text: string) => void;
}

/**
 * Pausar, retomar e cancelar a execução pelo serviço `run`, para quem tem `executions:manage`. O cancelamento pede
 * confirmação e aceita um motivo; cada pedido leva a chave da intenção, repetida se a pessoa tentar de novo. Numa
 * execução filha, pausar e retomar não aparecem (são da mãe) e o cancelamento avisa que vira intervenção na mãe.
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
  useFormGuard({ value: cancelling ? reason : '', pristine: '' });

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
  const child = run.parentRunId !== null;
  return (
    <div className="d-grid gap-2">
      <div className="d-flex flex-wrap gap-2">
        {child ? null : (
          <PauseToggle
            paused={paused}
            disabled={busy || pending}
            onToggle={() => void intervene(paused ? 'resume' : 'pause')}
          />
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
      {child ? (
        <p className="small text-body-secondary mb-0">
          Esta é uma execução filha: pausar e retomar valem na execução mãe, e
          as filhas acompanham. Cancelar vale e abre uma intervenção na mãe.
        </p>
      ) : null}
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
          <p className="mb-0">
            As etapas já concluídas que têm compensação abrem, da última para a
            primeira, uma tarefa para desfazê-las, e a execução só fecha como
            cancelada quando a última terminar.
          </p>
          {child ? (
            <p className="mb-0">
              Como esta é uma execução filha, o cancelamento abre uma
              intervenção na execução mãe, e uma pessoa decide lá o que fazer
              com a etapa.
            </p>
          ) : null}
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
