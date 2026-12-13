'use client';

import { useMemo } from 'react';

import { useOptionalSession } from '@/core/session/session-context';
import { sessionAllows } from '@/core/session/session-permissions';
import { RunControls } from '@/shared/process/run-controls';
import { timelineText } from '@/shared/process/timeline-text';

import { documentSteps } from '../viewer/document-steps';
import { ProcessRunViewer } from '../viewer/process-run-viewer';
import { runMarks } from './run-step-states';
import { runStatusText } from './run-texts';
import type { RunView } from './use-run-view';

const moment = new Intl.DateTimeFormat('pt-BR', {
  dateStyle: 'short',
  timeStyle: 'short',
});

function momentText(at: string): string {
  const date = new Date(at);
  return Number.isNaN(date.getTime()) ? '' : moment.format(date);
}

export interface RunSituationProps {
  readonly view: RunView;
  readonly workspaceId: string;
  /** O serviço aceitou um pedido de pausar, retomar ou cancelar; a tela lê de novo. */
  readonly onChanged: (text: string) => void;
}

/**
 * A situação de uma execução sobre o desenho da versão dela: o processo, a situação, a última mudança, os pedidos de
 * pausar, retomar e cancelar (para quem tem `executions:manage`) e o diagrama, com o registro de cada etapa tocada no
 * painel do bloco selecionado.
 */
export function RunSituation({
  view,
  workspaceId,
  onChanged,
}: Readonly<RunSituationProps>) {
  const { run, documentText, timeline } = view;
  const session = useOptionalSession();
  const canManage = sessionAllows({ session, permission: 'executions:manage' });
  const steps = useMemo(() => documentSteps(documentText), [documentText]);
  const marks = useMemo(
    () => runMarks({ run, timeline, steps }),
    [run, timeline, steps],
  );
  const latest = timeline[0];
  return (
    <div className="process-run">
      <div className="d-flex flex-wrap align-items-center gap-2 mb-1">
        <h2 className="h5 mb-0">{run.processName ?? 'Processo'}</h2>
        <span className="badge text-bg-secondary">
          Versão {run.processVersion}
        </span>
        <span className="badge border text-body">{runStatusText(run)}</span>
      </div>
      <p className="small text-body-secondary mb-2">
        Iniciada em {momentText(run.startedAt)}
        {run.trigger === 'manual'
          ? ', à mão no cartão'
          : ', pela coluna do vínculo'}
        .
        {latest
          ? ` Última mudança: ${timelineText(latest)} (${momentText(latest.occurredAt)}).`
          : ''}
        {run.closing?.reason ? ` ${run.closing.reason}` : ''}
      </p>
      {canManage && run.lifecycle !== 'closed' ? (
        <div className="mb-2">
          <RunControls
            run={run}
            workspaceId={workspaceId}
            onChanged={onChanged}
          />
        </div>
      ) : null}
      <ProcessRunViewer
        documentText={documentText}
        states={marks.states}
        takenExits={marks.takenExits}
        progress={marks.progress}
        details={marks.details}
      />
    </div>
  );
}
