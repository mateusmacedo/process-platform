'use client';

import Link from 'next/link';
import { type ReactNode, useState } from 'react';

import { useOptionalSession } from '@/core/session/session-context';
import type { RealtimeStatus } from '@/shared/api/realtime-channel';
import { RUNS_HREF } from '@/shared/process/run-links';
import { RealtimeNote } from '@/shared/ui/realtime-note';
import { EmptyState, ErrorState, LoadingState } from '@/shared/ui/states';

import { RunSituation } from './run-situation';
import {
  type OlderTimeline,
  type RunViewReading,
  useRunView,
} from './use-run-view';

/** O cabeçalho da página; `parentRunId` é a execução mãe, ou `null` enquanto lê e quando a execução não é filha. */
export type RenderRunHeader = (parentRunId: string | null) => ReactNode;

interface RunReadingProps {
  readonly reading: RunViewReading;
  readonly reload: () => void;
  readonly older: OlderTimeline;
  readonly realtime: RealtimeStatus;
  readonly workspaceId: string;
}

function RunReading({
  reading,
  reload,
  older,
  realtime,
  workspaceId,
}: Readonly<RunReadingProps>) {
  const [notice, setNotice] = useState('');
  if (reading.kind === 'loading') {
    return <LoadingState label="Carregando a execução…" rows={4} />;
  }
  if (reading.kind === 'missing') {
    return (
      <EmptyState message="Esta execução não está no espaço, ou o início dela ainda não chegou.">
        <Link className="btn btn-outline-primary" href={RUNS_HREF}>
          Ver todas as execuções
        </Link>
      </EmptyState>
    );
  }
  if (reading.kind === 'failed') {
    return (
      <ErrorState
        message="Não foi possível carregar a execução."
        detail={reading.message}
        onRetry={reload}
      />
    );
  }
  return (
    <>
      <output className="d-block small text-success mb-2">{notice}</output>
      <RealtimeNote status={realtime} />
      <RunSituation
        view={reading.view}
        older={older}
        workspaceId={workspaceId}
        onChanged={(text) => {
          setNotice(text);
          reload();
        }}
      />
    </>
  );
}

interface WorkspaceRunDiagramProps {
  readonly workspaceId: string;
  readonly runId: string;
  readonly renderHeader?: RenderRunHeader;
}

function WorkspaceRunDiagram({
  workspaceId,
  runId,
  renderHeader,
}: Readonly<WorkspaceRunDiagramProps>) {
  const { reading, reload, older, realtime } = useRunView({
    workspaceId,
    runId,
  });
  const parentRunId =
    reading.kind === 'ready' ? reading.view.run.parentRunId : null;
  return (
    <>
      {renderHeader?.(parentRunId)}
      <RunReading
        reading={reading}
        reload={reload}
        older={older}
        realtime={realtime}
        workspaceId={workspaceId}
      />
    </>
  );
}

export interface RunDiagramProps {
  /** A execução pedida no endereço (`?run=<runId>`). */
  readonly runId: string;
  /** O cabeçalho da página, que a execução completa com o link da mãe quando é filha; sem ele, só o diagrama. */
  readonly renderHeader?: RenderRunHeader;
}

/** Diagrama da execução pedida no endereço, com a situação e o desenho lidos da API do painel (ADR 0017). */
export function RunDiagram({ runId, renderHeader }: Readonly<RunDiagramProps>) {
  const session = useOptionalSession();
  const workspaceId = session?.activeWorkspace?.id;
  if (!workspaceId) {
    return (
      <>
        {renderHeader?.(null)}
        <EmptyState message="Escolha um espaço de trabalho para ver a execução." />
      </>
    );
  }
  return (
    <WorkspaceRunDiagram
      key={workspaceId}
      workspaceId={workspaceId}
      runId={runId}
      renderHeader={renderHeader}
    />
  );
}
