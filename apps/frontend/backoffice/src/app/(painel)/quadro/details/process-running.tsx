import { CButton } from '@coreui/react';
import type { RefObject } from 'react';

import type { CatalogStore } from '@/shared/process/catalog-store';
import type { ProcessRun } from '@/shared/process/run';

import { RunDataList } from '@/shared/process/run-data-list';
import type { BoardCard, BoardLane } from '../model/board';
import { NO_PROCESS_DATA, type ProcessData } from '../model/process-data';
import type { ProcessSummary } from '../model/process-summary';
import type { CardProcessActions } from '../use-card-process';
import { ProcessDiagramLink } from './process-diagram-link';
import { ProcessHeading, ProcessProgress } from './process-heading';
import { ProcessStep } from './process-step';
import { ProcessTrail } from './process-trail';
import { ProcessVersionNotice } from './process-version-notice';

export interface ProcessRunningProps {
  /** Card dono do processo. */
  readonly card: BoardCard;
  readonly run: ProcessRun;
  readonly summary: ProcessSummary;
  /** O que as etapas produziram e como os campos das etapas ativas começam. */
  readonly data?: ProcessData;
  readonly lanes: readonly BoardLane[];
  /** Coluna de conclusão do quadro, quando ele tem uma. */
  readonly doneLaneId: string | undefined;
  /** Prefixo do código dos cards do quadro. */
  readonly keyPrefix: string;
  readonly actions: CardProcessActions;
  readonly onOpenCard: (cardId: string) => void;
  /** A pessoa pediu para cancelar; quem confirma é a janela da seção. */
  readonly onRequestCancel: () => void;
  /** O botão "Cancelar processo", para o foco voltar a ele quando a pessoa desiste. */
  readonly cancelRef: RefObject<HTMLButtonElement | null>;
  readonly catalogStore?: CatalogStore;
}

const moment = new Intl.DateTimeFormat('pt-BR', {
  dateStyle: 'short',
  timeStyle: 'short',
});

/** Data e hora curtas da pausa; vazio quando o instante é ilegível. */
function pausedSince(at: string): string {
  const date = new Date(at);
  return Number.isNaN(date.getTime()) ? '' : moment.format(date);
}

/** Aviso da pausa; `since` é a data e a hora em que ela começou, vazio quando o instante é ilegível. */
function pauseNotice(since: string): string {
  const pause = since ? `Processo pausado desde ${since}` : 'Processo pausado';
  return `${pause}. As etapas não avançam até a retomada, e os prazos continuam correndo.`;
}

/**
 * Processo em andamento no card: qual é, quanto já andou, as etapas em que está parado, com o que cada uma pede e
 * aceita, o diagrama, a trilha do que já aconteceu, a pausa e o cancelamento. Pausado, as etapas aparecem só pelo
 * nome, sem as ações, até a retomada.
 */
export function ProcessRunning({
  card,
  run,
  summary,
  data = NO_PROCESS_DATA,
  lanes,
  doneLaneId,
  keyPrefix,
  actions,
  onOpenCard,
  onRequestCancel,
  cancelRef,
  catalogStore,
}: Readonly<ProcessRunningProps>) {
  const paused = run.pausedAt !== undefined;
  const since = run.pausedAt ? pausedSince(run.pausedAt) : '';
  return (
    <div className="d-grid gap-2">
      <div>
        <ProcessHeading run={run} />
        <ProcessProgress progress={summary.progress} />
        <ProcessVersionNotice run={run} catalogStore={catalogStore} />
      </div>
      {paused ? (
        <output className="d-block alert alert-warning small py-2 mb-0">
          {pauseNotice(since)}
        </output>
      ) : null}
      {paused && summary.steps.length > 0 ? (
        <ul className="small mb-0" aria-label="Etapas paradas na pausa">
          {summary.steps.map((step) => (
            <li key={step.active.token.id}>{step.active.step.label}</li>
          ))}
        </ul>
      ) : null}
      {!paused && summary.steps.length > 0 ? (
        <ul
          className="list-unstyled d-grid gap-2 mb-0"
          aria-label="Etapas em andamento"
        >
          {summary.steps.map((step) => (
            <ProcessStep
              key={step.active.token.id}
              step={step}
              lanes={lanes}
              doneLaneId={doneLaneId}
              actions={actions}
              onOpenCard={onOpenCard}
              initial={data.initials[step.active.token.id]}
            />
          ))}
        </ul>
      ) : null}
      {summary.steps.length === 0 ? (
        <p className="small text-body-secondary mb-0">
          Nenhuma etapa à espera de ação.
        </p>
      ) : null}
      <ProcessDiagramLink card={card} run={run} keyPrefix={keyPrefix} />
      <RunDataList steps={data.steps} />
      <ProcessTrail log={run.log} />
      <div className="d-flex flex-wrap gap-2">
        <CButton
          type="button"
          color="secondary"
          variant="outline"
          size="sm"
          onClick={() =>
            actions.advance({
              action: { kind: paused ? 'resume' : 'pause' },
              announcement: paused
                ? `Processo ${run.name} retomado.`
                : `Processo ${run.name} pausado.`,
            })
          }
        >
          {paused ? 'Retomar processo' : 'Pausar processo'}
        </CButton>
        <CButton
          ref={cancelRef}
          type="button"
          color="danger"
          variant="outline"
          size="sm"
          onClick={onRequestCancel}
        >
          Cancelar processo
        </CButton>
      </div>
    </div>
  );
}
