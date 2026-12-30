'use client';

import { type ReactNode, useState } from 'react';

import { useOptionalSession } from '@/core/session/session-context';
import type { RealtimeStatus } from '@/shared/api/realtime-channel';
import type { RunData } from '@/shared/api/run-contract';
import { useScreenReady } from '@/shared/hooks/use-screen-ready';
import { RUNS_HREF } from '@/shared/process/run-links';
import {
  type LinkedRunVersions,
  useLinkedRunVersions,
} from '@/shared/process/use-linked-run-version';
import { PanelLink } from '@/shared/ui/panel-link';
import { RealtimeNote } from '@/shared/ui/realtime-note';
import { EmptyState, ErrorState, LoadingState } from '@/shared/ui/states';

import { RunCorrelation } from './run-correlation';
import { RunDataList } from './run-data';
import { RunSituation } from './run-situation';
import {
  type OlderTimeline,
  type RunViewReading,
  useRunView,
} from './use-run-view';

/** Os vínculos da execução com as outras: a mãe (quando é filha) e as de origem e destino da migração. */
export interface RunLinks {
  readonly parentRunId: string | null;
  readonly migratedFrom: string | null;
  readonly migratedTo: string | null;
  /** A versão do processo na execução de origem; `null` enquanto lê ou se a leitura falhar. */
  readonly migratedFromVersion: number | null;
  /** A versão do processo na execução de destino; `null` enquanto lê ou se a leitura falhar. */
  readonly migratedToVersion: number | null;
}

/** Sem vínculos: enquanto a execução é lida, ou quando não há execução. */
export const NO_RUN_LINKS: RunLinks = {
  parentRunId: null,
  migratedFrom: null,
  migratedTo: null,
  migratedFromVersion: null,
  migratedToVersion: null,
};

/** O cabeçalho da página, com os vínculos da execução; `NO_RUN_LINKS` enquanto lê. */
export type RenderRunHeader = (links: RunLinks) => ReactNode;

function runLinksOf(run: RunData, versions: LinkedRunVersions): RunLinks {
  return {
    parentRunId: run.parentRunId,
    migratedFrom: run.migratedFrom ?? null,
    migratedTo: run.migratedTo ?? null,
    migratedFromVersion: versions.from,
    migratedToVersion: versions.to,
  };
}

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
        <PanelLink className="btn btn-outline-primary" href={RUNS_HREF}>
          Ver todas as execuções
        </PanelLink>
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
      <RunCorrelation
        run={reading.view.run}
        documentText={reading.view.documentText}
      />
      <RunDataList
        run={reading.view.run}
        documentText={reading.view.documentText}
        workspaceId={workspaceId}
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
  useScreenReady(reading.kind !== 'ready');
  const linked = useLinkedRunVersions({
    workspaceId,
    migratedFrom:
      reading.kind === 'ready' ? (reading.view.run.migratedFrom ?? null) : null,
    migratedTo:
      reading.kind === 'ready' ? (reading.view.run.migratedTo ?? null) : null,
  });
  const links =
    reading.kind === 'ready'
      ? runLinksOf(reading.view.run, linked)
      : NO_RUN_LINKS;
  return (
    <>
      {renderHeader?.(links)}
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
        {renderHeader?.(NO_RUN_LINKS)}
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
