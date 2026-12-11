'use client';

import Link from 'next/link';
import { useState } from 'react';

import { useOptionalSession } from '@/core/session/session-context';
import { RUNS_HREF } from '@/shared/process/run-links';
import { EmptyState, ErrorState, LoadingState } from '@/shared/ui/states';

import { RunSituation } from './run-situation';
import { useRunView } from './use-run-view';

interface WorkspaceRunDiagramProps {
  readonly workspaceId: string;
  readonly runId: string;
}

function WorkspaceRunDiagram({
  workspaceId,
  runId,
}: Readonly<WorkspaceRunDiagramProps>) {
  const { reading, reload } = useRunView({ workspaceId, runId });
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
      <RunSituation
        view={reading.view}
        workspaceId={workspaceId}
        onChanged={(text) => {
          setNotice(text);
          reload();
        }}
      />
    </>
  );
}

export interface RunDiagramProps {
  /** A execução pedida no endereço (`?run=<runId>`). */
  readonly runId: string;
}

/** Diagrama da execução pedida no endereço, com a situação e o desenho lidos da API do painel (ADR 0017). */
export function RunDiagram({ runId }: Readonly<RunDiagramProps>) {
  const session = useOptionalSession();
  const workspaceId = session?.activeWorkspace?.id;
  if (!workspaceId) {
    return (
      <EmptyState message="Escolha um espaço de trabalho para ver a execução." />
    );
  }
  return (
    <WorkspaceRunDiagram
      key={workspaceId}
      workspaceId={workspaceId}
      runId={runId}
    />
  );
}
