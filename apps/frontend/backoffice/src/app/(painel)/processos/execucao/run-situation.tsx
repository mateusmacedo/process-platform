'use client';

import { useMemo } from 'react';

import { useOptionalSession } from '@/core/session/session-context';
import { sessionAllows } from '@/core/session/session-permissions';
import type { TimelineEntry } from '@/shared/api/run-contract';
import { incidentActivations } from '@/shared/process/incident-wait';
import { ProcessTimeline } from '@/shared/process/process-timeline';
import { RunControls } from '@/shared/process/run-controls';
import { INCIDENTS_HREF } from '@/shared/process/run-links';
import { runStartedText } from '@/shared/process/run-start-text';
import { SignalRegistration } from '@/shared/process/signal-registration';
import { useRunChildren } from '@/shared/process/use-run-children';
import { useRunIncidents } from '@/shared/process/use-run-incidents';
import { PanelLink } from '@/shared/ui/panel-link';

import { documentBoundaries } from '../viewer/document-boundaries';
import { documentSteps } from '../viewer/document-steps';
import { MessageRegistration } from '../viewer/message-registration';
import { ProcessRunViewer } from '../viewer/process-run-viewer';
import { AdHocActivities } from './ad-hoc-activities';
import { timedActivations } from './run-closing-records';
import { runTimelineText } from './run-decisions';
import { runMarks } from './run-step-states';
import { runStatusText } from './run-texts';
import type { OlderTimeline, RunView } from './use-run-view';
import { versionDeclarations } from './version-declarations';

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
  /** A página seguinte, mais antiga, da linha do tempo. */
  readonly older: OlderTimeline;
  readonly workspaceId: string;
  /** O serviço aceitou um pedido de pausar, retomar ou cancelar; a tela lê de novo. */
  readonly onChanged: (text: string) => void;
}

/**
 * A situação de uma execução sobre o desenho da versão dela: o processo, a situação, a última mudança, os pedidos de
 * pausar, retomar e cancelar (para quem tem `executions:manage`), as atividades avulsas e o diagrama, com o registro de
 * cada etapa tocada no painel do bloco selecionado, onde a etapa que espera um sinal ou uma mensagem oferece o registro
 * dele (também com `executions:manage`) e a que parou num incidente diz a causa e leva à tela das intervenções; a que
 * espera uma execução filha diz o estado dela e leva ao diagrama dela.
 */
export function RunSituation({
  view,
  older,
  workspaceId,
  onChanged,
}: Readonly<RunSituationProps>) {
  const { run, documentText, timeline } = view;
  const session = useOptionalSession();
  const canManage = sessionAllows({ session, permission: 'executions:manage' });
  const acceptsEvent =
    canManage && (run.lifecycle === 'active' || run.lifecycle === 'paused');
  const steps = useMemo(() => documentSteps(documentText), [documentText]);
  const boundaries = useMemo(
    () => documentBoundaries(documentText),
    [documentText],
  );
  const declarations = useMemo(
    () => versionDeclarations(documentText),
    [documentText],
  );
  const incidents = useRunIncidents({ workspaceId, run });
  const children = useRunChildren({ workspaceId, run });
  const marks = useMemo(
    () =>
      runMarks({
        run,
        timeline,
        steps,
        boundaries,
        declarations,
        incidents,
        children,
      }),
    [run, timeline, steps, boundaries, declarations, incidents, children],
  );
  const timers = useMemo(() => timedActivations(timeline), [timeline]);
  const latest = timeline[0];
  const textOf = (entry: TimelineEntry) =>
    runTimelineText({ entry, boundaries, timers });
  return (
    <div className="process-run">
      <div className="d-flex flex-wrap align-items-center gap-2 mb-1">
        <h2 className="h5 mb-0">{run.processName ?? 'Processo'}</h2>
        <span className="badge text-bg-secondary">
          Versão {run.processVersion}
        </span>
        <span className="badge border text-body">{runStatusText(run)}</span>
        {run.parentRunId === null ? null : (
          <span className="badge text-bg-info">Execução filha</span>
        )}
      </div>
      <p className="small text-body-secondary mb-2">
        Iniciada em {momentText(run.startedAt)}, {runStartedText(run)}.
        {latest
          ? ` Última mudança: ${textOf(latest)} (${momentText(latest.occurredAt)}).`
          : ''}
        {run.closing?.reason ? ` ${run.closing.reason}` : ''}
      </p>
      {incidentActivations(run).length > 0 ? (
        <output className="d-block small text-danger mb-2">
          Há etapas paradas que esperam uma pessoa resolver.{' '}
          <PanelLink href={INCIDENTS_HREF}>Abrir as intervenções</PanelLink>
        </output>
      ) : null}
      <div className="d-flex flex-wrap column-gap-2">
        {canManage && run.lifecycle !== 'closed' ? (
          <div className="mb-2">
            <RunControls
              run={run}
              workspaceId={workspaceId}
              onChanged={onChanged}
            />
          </div>
        ) : null}
        <AdHocActivities
          run={run}
          workspaceId={workspaceId}
          canManage={canManage}
          onChanged={onChanged}
        />
      </div>
      <SignalRegistration
        workspaceId={workspaceId}
        runId={run.runId}
        enabled={acceptsEvent}
        onDone={onChanged}
      >
        <MessageRegistration
          workspaceId={workspaceId}
          runId={run.runId}
          enabled={acceptsEvent}
          onDone={onChanged}
        >
          <ProcessRunViewer
            documentText={documentText}
            states={marks.states}
            takenExits={marks.takenExits}
            progress={marks.progress}
            details={marks.details}
            operations={view.operations}
            printable
          />
        </MessageRegistration>
      </SignalRegistration>
      <div className="mt-3">
        <ProcessTimeline
          entries={timeline}
          hasMore={view.timelineCursor !== null}
          onLoadMore={older.load}
          loadingMore={older.loading}
          error={older.error}
          textOf={textOf}
        />
      </div>
    </div>
  );
}
