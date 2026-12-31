'use client';

import { useId } from 'react';

import type { RunActivation } from '@/shared/api/run-contract';
import { useRealtime } from '@/shared/hooks/use-realtime';
import { ProcessTimeline } from '@/shared/process/process-timeline';
import { RunControls } from '@/shared/process/run-controls';
import { runDiagramHref } from '@/shared/process/run-links';
import { useLinkedRunVersions } from '@/shared/process/use-linked-run-version';
import { useRunIncidents } from '@/shared/process/use-run-incidents';
import { PanelLink } from '@/shared/ui/panel-link';
import { RealtimeNote } from '@/shared/ui/realtime-note';
import { ErrorState, LoadingState } from '@/shared/ui/states';

import type { BoardCommands } from '../board-commands';
import type { Announce } from '../board-notices';
import {
  type CardProcessScope,
  useCardProcessScope,
} from '../card-process-scope';
import type { BoardCard, BoardLane } from '../model/board';
import { CapacityRetry } from './capacity-retry';
import { runSituation } from './card-run-situation';
import { PathExplanation } from './path-explanation';
import { ProcessDataSection } from './process-data-section';
import { ProcessSituation } from './process-situation';
import { ProcessStart } from './process-start';
import { ProcessSteps } from './process-steps';
import { useCardReread } from './use-card-reread';
import { type CardRunReading, useCardRun } from './use-card-run';
import { respondsToAStep, useStepTasks } from './use-step-tasks';

export interface ProcessSectionProps {
  readonly card: BoardCard;
  readonly commands: Pick<
    BoardCommands,
    'startRun' | 'delegateTask' | 'rereadCard'
  >;
  readonly onOpenCard: (cardId: string) => void;
  readonly onAnnounce?: Announce;
  /** As colunas do quadro, que dão o nome, a ocupação e o limite da coluna em que o card espera vaga. */
  readonly lanes?: readonly BoardLane[];
}

const NO_ACTIVATIONS: readonly RunActivation[] = [];

interface LoadedProcessProps extends ProcessSectionProps {
  readonly scope: CardProcessScope;
  readonly reading: CardRunReading;
}

/** A situação do processo, as etapas, os pedidos e a linha do tempo, com a execução já lida. */
function LoadedProcess({
  card,
  commands,
  onOpenCard,
  onAnnounce,
  lanes,
  scope,
  reading,
}: Readonly<LoadedProcessProps>) {
  const { run } = reading;
  const { workspaceId, boardId, permissions } = scope;
  useCardReread({ card, run, reread: commands.rereadCard });
  const readings = useStepTasks({
    workspaceId,
    activations: run?.activations ?? NO_ACTIVATIONS,
  });
  const incidents = useRunIncidents({ workspaceId, run });
  const linkedVersions = useLinkedRunVersions({
    workspaceId,
    migratedFrom: run?.migratedFrom ?? null,
    migratedTo: run?.migratedTo ?? null,
  });
  const situation = runSituation({
    reserved: card.run,
    run,
    linkedVersions,
    latest: reading.timeline[0],
    canDecide: permissions.decide,
    respondsToStep: respondsToAStep({ run, readings }),
    capacityWait: card.capacityWait,
    lanes,
    canRetryWait: permissions.updateBoard,
    canSignal: permissions.manage,
    incidents,
    canResolveIncident: permissions.manage,
  });
  const canRetryWait =
    situation.kind === 'capacity-expired' && permissions.updateBoard;
  const inProgress = run !== null && run.lifecycle !== 'closed';
  const canStart =
    card.run === undefined &&
    !inProgress &&
    permissions.start &&
    boardId !== undefined;

  function changed(text: string) {
    onAnnounce?.(text);
    reading.reload();
  }

  return (
    <div className="d-grid gap-2">
      <ProcessSituation situation={situation} run={run} />
      {canRetryWait ? (
        <CapacityRetry
          cardId={card.id}
          workspaceId={workspaceId}
          reread={commands.rereadCard}
          onRetried={(text) => onAnnounce?.(text)}
        />
      ) : null}
      {run && inProgress ? (
        <ProcessSteps
          run={run}
          readings={readings}
          incidents={incidents}
          cardId={card.id}
          workspaceId={workspaceId}
          permissions={permissions}
          commands={commands}
          onChanged={changed}
          onStale={reading.reload}
          onDelegated={(childId) => {
            onAnnounce?.('Cartão filho criado para executar a etapa.');
            onOpenCard(childId);
          }}
        />
      ) : null}
      {run && inProgress && permissions.manage ? (
        <RunControls run={run} workspaceId={workspaceId} onChanged={changed} />
      ) : null}
      {canStart && boardId !== undefined ? (
        <ProcessStart
          card={card}
          workspaceId={workspaceId}
          boardId={boardId}
          commands={commands}
          onStarted={(label) =>
            onAnnounce?.(`Início do processo ${label} pedido.`)
          }
        />
      ) : null}
      {card.run?.startPending && run === null ? (
        <div>
          <button
            type="button"
            className="btn btn-sm btn-outline-secondary"
            onClick={reading.reload}
          >
            Ler de novo
          </button>
        </div>
      ) : null}
      {run ? (
        <>
          <ProcessDataSection run={run} workspaceId={workspaceId} />
          <ProcessTimeline
            entries={reading.timeline}
            hasMore={reading.hasMoreTimeline}
            onLoadMore={reading.loadMoreTimeline}
            loadingMore={reading.loadingMoreTimeline}
            error={reading.timelineError}
          />
          <PanelLink href={runDiagramHref(run.runId)} className="small">
            Ver diagrama da execução
          </PanelLink>
        </>
      ) : null}
    </div>
  );
}

interface ProcessReadingProps extends ProcessSectionProps {
  readonly scope: CardProcessScope;
}

function ProcessReading(props: Readonly<ProcessReadingProps>) {
  const { card, scope } = props;
  const reading = useCardRun({
    workspaceId: scope.workspaceId,
    cardId: card.id,
    reserved: card.run,
  });
  const realtime = useRealtime({
    workspaceId: scope.workspaceId,
    resources: [`card:${card.id}`],
    enabled: reading.phase.kind === 'ready',
    onChange: reading.reload,
    onResync: reading.reload,
  });
  if (reading.phase.kind === 'loading') {
    return <LoadingState rows={2} label="Lendo o processo do cartão…" />;
  }
  if (reading.phase.kind === 'failed') {
    return (
      <ErrorState
        message="Não foi possível ler o processo do cartão."
        detail={reading.phase.message}
        onRetry={reading.retry}
      />
    );
  }
  return (
    <>
      <RealtimeNote status={realtime} />
      <LoadedProcess {...props} reading={reading} />
    </>
  );
}

/**
 * Seção "Processo" do painel do card, lida do serviço `run`: a situação (com a causa, a última mudança e a próxima
 * ação, e a espera por vaga na coluna do marco que o `board` guarda no card, com "Tentar de novo" quando vence), as
 * etapas em curso com decidir e delegar, os pedidos de pausar, retomar e cancelar, o início à mão, os dados do processo
 * e a linha do tempo. "Explicar caminho" não depende de ver execuções: o serviço responde com o que a pessoa pode ler.
 * Quando a execução lida começou ou terminou sem o card saber, pede ao quadro a
 * releitura dele. Cada ação aparece só para quem tem a permissão dela; a autorização de verdade é do servidor.
 */
export function ProcessSection(props: Readonly<ProcessSectionProps>) {
  const headingId = useId();
  const scope = useCardProcessScope();
  return (
    <section aria-labelledby={headingId} className="kanban-process">
      <h3 id={headingId} className="h6">
        Processo
      </h3>
      {!scope?.permissions.read ? (
        <p className="small text-body-secondary mb-0">
          Ver o processo do cartão pede a permissão de ver execuções neste
          espaço.
        </p>
      ) : (
        <ProcessReading {...props} scope={scope} />
      )}
      {scope ? (
        <PathExplanation
          key={props.card.id}
          workspaceId={scope.workspaceId}
          cardId={props.card.id}
          lanes={props.lanes}
        />
      ) : null}
    </section>
  );
}
