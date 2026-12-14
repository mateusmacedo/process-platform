import { cilX } from '@coreui/icons';
import CIcon from '@coreui/icons-react';
import { CButton } from '@coreui/react';
import { useId } from 'react';

import type { SignalWait } from '@/shared/process/signal-wait';
import type { RunEvent } from '@/shared/process/step-marks';

import { RunMarkBadge } from './run-mark-badge';
import { RunStepActivities } from './run-step-activities';
import { RunStepChildren } from './run-step-children';
import { RunStepCompensations } from './run-step-compensations';
import { RunStepIncidents } from './run-step-incidents';
import { RunStepItems } from './run-step-items';
import { RunStepSignals } from './run-step-signals';
import { RunStepTimers } from './run-step-timers';
import type {
  AttachedException,
  BlockInfo,
  BlockRef,
  StepConnection,
  StepDetails,
} from './step-details';

const moment = new Intl.DateTimeFormat('pt-BR', {
  dateStyle: 'short',
  timeStyle: 'short',
});

/** Data e hora curtas, no fuso de quem vê; vazio quando o instante é ilegível. */
function momentText(at: string): string {
  const date = new Date(at);
  return Number.isNaN(date.getTime()) ? '' : moment.format(date);
}

interface WithDetailParams {
  readonly text: string;
  /** O que o motor registrou junto: o ramo, o desfecho ou a observação dele. */
  readonly detail: string | undefined;
}

function withDetail({ text, detail }: WithDetailParams): string {
  return detail ? `${text}: ${detail}` : text;
}

/** O registro da trilha dito de dentro da etapa: sem repetir o nome dela, que já é o título do painel. */
function eventText(event: RunEvent): string {
  const { detail } = event;
  switch (event.kind) {
    case 'started':
      return 'Processo iniciado';
    case 'step':
      return withDetail({ text: 'Concluída', detail });
    case 'choice':
      return withDetail({ text: 'Caminho escolhido', detail });
    case 'approval':
      return withDetail({ text: 'Parecer', detail });
    case 'event':
      return withDetail({ text: 'Exceção', detail });
    case 'path-ended':
      return withDetail({ text: 'Caminho encerrado', detail });
    case 'finished':
      return withDetail({ text: 'Fim do processo', detail });
    case 'cancelled':
      return withDetail({ text: 'Processo cancelado', detail });
    case 'delegated':
      return 'Entregue a um card filho';
    case 'paused':
      return 'Processo pausado';
    case 'resumed':
      return 'Processo retomado';
    case 'milestone':
      return withDetail({ text: 'Marco alcançado', detail });
    case 'rule':
      return withDetail({ text: 'Regra', detail });
    case 'loop':
      return withDetail({ text: 'Passagem pelo laço', detail });
  }
}

interface StepEventProps {
  readonly event: RunEvent;
}

function StepEvent({ event }: Readonly<StepEventProps>) {
  const when = momentText(event.at);
  return (
    <li>
      <span>{eventText(event)}</span>
      <span className="d-block text-body-secondary">
        {when ? <time dateTime={event.at}>{when}</time> : null}
        {event.by ? ` · por ${event.by}` : null}
      </span>
      {event.note ? <span className="d-block">{event.note}</span> : null}
    </li>
  );
}

interface StepRecordsProps {
  readonly details: StepDetails;
}

/** O que a etapa deixou na execução: os dados para as etapas seguintes e os registros da trilha dela. */
function StepRecords({ details }: Readonly<StepRecordsProps>) {
  const dataId = useId();
  const eventsId = useId();
  const { entries, events } = details;
  if (entries.length === 0 && events.length === 0) {
    return (
      <p className="small text-body-secondary mb-2">
        A execução ainda não deixou dados nem registros nesta etapa.
      </p>
    );
  }
  return (
    <>
      {entries.length > 0 ? (
        <section aria-labelledby={dataId} className="mb-2">
          <h4 id={dataId} className="process-run-panel__title">
            Dados da etapa
          </h4>
          <dl className="kanban-process__facts small mb-0">
            {entries.map((entry) => (
              <div key={entry.label}>
                <dt>{entry.label}</dt>
                <dd>{entry.value}</dd>
              </div>
            ))}
          </dl>
        </section>
      ) : null}
      {events.length > 0 ? (
        <section aria-labelledby={eventsId} className="mb-2">
          <h4 id={eventsId} className="process-run-panel__title">
            Registros
          </h4>
          <ol className="list-unstyled d-grid gap-2 small mb-0">
            {events.map((event, index) => (
              // biome-ignore lint/suspicious/noArrayIndexKey: o registro não tem identidade própria e a trilha só cresce no fim
              <StepEvent key={`${event.at}-${index}`} event={event} />
            ))}
          </ol>
        </section>
      ) : null}
    </>
  );
}

interface ConnectionsProps {
  readonly title: string;
  readonly connections: readonly StepConnection[];
  readonly onSelectBlock: (nodeId: string) => void;
}

/** Os blocos ligados ao selecionado, de um dos lados; cada um leva a seleção para ele. */
function Connections({
  title,
  connections,
  onSelectBlock,
}: Readonly<ConnectionsProps>) {
  const titleId = useId();
  if (connections.length === 0) {
    return null;
  }
  return (
    <section aria-labelledby={titleId} className="mb-2">
      <h4 id={titleId} className="process-run-panel__title">
        {title}
      </h4>
      <ul className="list-unstyled d-grid gap-1 small mb-0">
        {connections.map((connection) => (
          <li key={connection.edgeId}>
            <button
              type="button"
              className="btn btn-link btn-sm p-0 text-start"
              onClick={() => onSelectBlock(connection.nodeId)}
            >
              {connection.name}
            </button>
            {connection.label ? (
              <span className="text-body-secondary">
                {` · ${connection.label}`}
              </span>
            ) : null}
            {connection.taken ? (
              <span className="text-success-emphasis"> · percorrido</span>
            ) : null}
          </li>
        ))}
      </ul>
    </section>
  );
}

interface OwnerProps {
  readonly owner: BlockRef | undefined;
  readonly onSelectBlock: (nodeId: string) => void;
}

/** A etapa a que a exceção selecionada está presa. */
function Owner({ owner, onSelectBlock }: Readonly<OwnerProps>) {
  if (owner === undefined) {
    return null;
  }
  return (
    <p className="small mb-2">
      <span className="fw-semibold">Presa à etapa: </span>
      <button
        type="button"
        className="btn btn-link btn-sm p-0 align-baseline"
        onClick={() => onSelectBlock(owner.nodeId)}
      >
        {owner.name}
      </button>
    </p>
  );
}

interface ExceptionsProps {
  readonly exceptions: readonly AttachedException[];
  readonly onSelectBlock: (nodeId: string) => void;
}

/** As exceções presas à etapa selecionada: o gatilho de cada uma, se a execução desviou por ela e para onde leva. */
function Exceptions({ exceptions, onSelectBlock }: Readonly<ExceptionsProps>) {
  const titleId = useId();
  if (exceptions.length === 0) {
    return null;
  }
  return (
    <section aria-labelledby={titleId} className="mb-2">
      <h4 id={titleId} className="process-run-panel__title">
        Exceções desta etapa
      </h4>
      <ul className="list-unstyled d-grid gap-1 small mb-0">
        {exceptions.map((exception) => (
          <li key={exception.nodeId}>
            <button
              type="button"
              className="btn btn-link btn-sm p-0 text-start"
              onClick={() => onSelectBlock(exception.nodeId)}
            >
              {exception.name}
            </button>
            <span className="text-body-secondary">
              {` · ${exception.trigger}`}
            </span>
            {exception.raised ? (
              <span className="text-danger-emphasis"> · acionada</span>
            ) : null}
            {exception.leadsTo.length > 0 ? (
              <span className="d-block text-body-secondary">
                {`Leva a ${exception.leadsTo.join(', ')}`}
              </span>
            ) : null}
          </li>
        ))}
      </ul>
    </section>
  );
}

interface StepIndexProps {
  readonly touched: readonly StepDetails[];
  readonly onOpenStep: (stepRef: string) => void;
}

/** Sem bloco selecionado: as etapas por onde a execução já passou ou está, cada uma levando ao bloco dela. */
function StepIndex({ touched, onOpenStep }: Readonly<StepIndexProps>) {
  const headingId = useId();
  return (
    <aside className="process-run-panel" aria-labelledby={headingId}>
      <h3 id={headingId} className="h6">
        Etapas da execução
      </h3>
      <p className="small text-body-secondary mb-2">
        Selecione um bloco no diagrama, ou uma etapa desta lista, para ver a
        situação e os dados dela.
      </p>
      {touched.length === 0 ? (
        <p className="small text-body-secondary mb-0">
          A execução ainda não passou por nenhuma etapa.
        </p>
      ) : (
        <ul className="list-unstyled d-grid gap-1 small mb-0">
          {touched.map((step) => (
            <li
              key={step.stepRef}
              className="d-flex flex-wrap align-items-center gap-2"
            >
              <button
                type="button"
                className="btn btn-link btn-sm p-0 text-start"
                onClick={() => onOpenStep(step.stepRef)}
              >
                {step.name}
              </button>
              {step.state ? <RunMarkBadge mark={step.state} /> : null}
            </li>
          ))}
        </ul>
      )}
    </aside>
  );
}

export interface RunStepPanelProps {
  /** Bloco selecionado no diagrama; sem ele, o painel mostra o índice das etapas. */
  readonly block: BlockInfo | null;
  /** O que a execução guardou da etapa do bloco; o bloco que não é etapa, como o Evento de exceção, não tem. */
  readonly details?: StepDetails;
  /** Etapas que a execução já tocou, na ordem do roteiro. */
  readonly touched: readonly StepDetails[];
  /** Seleciona outro bloco do mesmo nível. */
  readonly onSelectBlock: (nodeId: string) => void;
  /** Leva à etapa, abrindo o subprocesso dela quando for o caso. */
  readonly onOpenStep: (stepRef: string) => void;
  readonly onClose: () => void;
  /** Abre o registro do sinal da etapa; sem ele, o painel não oferece o registro. */
  readonly onRegisterSignal?: (wait: SignalWait) => void;
}

/**
 * Painel ao lado do diagrama da execução. Com um bloco selecionado, mostra a situação dele, o que a etapa deixou e as
 * ligações que chegam e saem, que são o caminho para percorrer o processo sem depender do desenho. Sem seleção,
 * lista as etapas da execução.
 */
export function RunStepPanel({
  block,
  details,
  touched,
  onSelectBlock,
  onOpenStep,
  onClose,
  onRegisterSignal,
}: Readonly<RunStepPanelProps>) {
  const headingId = useId();
  if (block === null) {
    return <StepIndex touched={touched} onOpenStep={onOpenStep} />;
  }
  return (
    <aside className="process-run-panel" aria-labelledby={headingId}>
      <div className="d-flex align-items-start gap-2 mb-2">
        <div className="flex-grow-1">
          <h3 id={headingId} className="h6 mb-0">
            {block.name}
          </h3>
          <span className="small text-body-secondary">{block.kindLabel}</span>
        </div>
        <CButton
          color="secondary"
          variant="ghost"
          size="sm"
          aria-label="Fechar os detalhes do bloco"
          onClick={onClose}
        >
          <CIcon icon={cilX} aria-hidden="true" />
        </CButton>
      </div>
      <p className="mb-2">
        {block.mark ? (
          <RunMarkBadge mark={block.mark} />
        ) : (
          <span className="small text-body-secondary">
            A execução ainda não chegou a este bloco.
          </span>
        )}
      </p>
      <Owner owner={block.owner} onSelectBlock={onSelectBlock} />
      <RunStepItems items={details?.openItems ?? []} />
      <RunStepTimers dueAts={details?.timerDueAts ?? []} />
      <RunStepSignals
        waits={details?.signalWaits ?? []}
        onRegister={onRegisterSignal}
      />
      <RunStepIncidents waits={details?.incidentWaits ?? []} />
      <RunStepChildren waits={details?.childWaits ?? []} />
      <RunStepActivities waits={details?.activityWaits ?? []} />
      <RunStepCompensations compensations={details?.compensations ?? []} />
      {details ? <StepRecords details={details} /> : null}
      <Exceptions exceptions={block.exceptions} onSelectBlock={onSelectBlock} />
      <Connections
        title="Chega de"
        connections={block.incoming}
        onSelectBlock={onSelectBlock}
      />
      <Connections
        title="Segue para"
        connections={block.outgoing}
        onSelectBlock={onSelectBlock}
      />
    </aside>
  );
}
