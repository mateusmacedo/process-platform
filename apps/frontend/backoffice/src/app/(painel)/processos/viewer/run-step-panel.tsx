import { cilX } from '@coreui/icons';
import CIcon from '@coreui/icons-react';
import { CButton } from '@coreui/react';
import { useId } from 'react';
import type { MessageWait } from '@/shared/process/message-wait';
import type { SignalWait } from '@/shared/process/signal-wait';
import { RunMarkBadge } from './run-mark-badge';
import { RunStepActivities } from './run-step-activities';
import { RunStepBoundaries } from './run-step-boundaries';
import { RunStepChildren } from './run-step-children';
import { RunStepCompensations } from './run-step-compensations';
import { RunStepIncidents } from './run-step-incidents';
import { RunStepInstances } from './run-step-instances';
import { RunStepItems } from './run-step-items';
import {
  RunStepConnections,
  RunStepExceptions,
  RunStepOwner,
} from './run-step-links';
import { RunStepMessages } from './run-step-messages';
import { RunStepOperations } from './run-step-operations';
import { RunStepRecords } from './run-step-records';
import { RunStepSignals } from './run-step-signals';
import { RunStepTimers } from './run-step-timers';
import type { BlockInfo, StepDetails } from './step-details';
import type { StepOperation } from './step-operations';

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
  /** O que a execução guardou da etapa do bloco; o bloco que não é etapa, como o Evento de borda, não tem. */
  readonly details?: StepDetails;
  /** As operações de serviço que valem no bloco. */
  readonly operations?: readonly StepOperation[];
  /** Etapas que a execução já tocou, na ordem do roteiro. */
  readonly touched: readonly StepDetails[];
  /** Seleciona outro bloco do mesmo nível. */
  readonly onSelectBlock: (nodeId: string) => void;
  /** Leva à etapa, abrindo o subprocesso dela quando for o caso. */
  readonly onOpenStep: (stepRef: string) => void;
  readonly onClose: () => void;
  /** Abre o registro do sinal da etapa; sem ele, o painel não oferece o registro. */
  readonly onRegisterSignal?: (wait: SignalWait) => void;
  /** Abre o registro de uma mensagem que a etapa espera; sem ele, o painel não oferece o registro. */
  readonly onRegisterMessage?: (wait: MessageWait) => void;
}

/**
 * Painel ao lado do diagrama da execução. Com um bloco selecionado, mostra a situação dele, o que a etapa deixou e as
 * ligações que chegam e saem, que são o caminho para percorrer o processo sem depender do desenho. Sem seleção,
 * lista as etapas da execução.
 */
export function RunStepPanel({
  block,
  details,
  operations = [],
  touched,
  onSelectBlock,
  onOpenStep,
  onClose,
  onRegisterSignal,
  onRegisterMessage,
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
            {block.outOfFlow
              ? 'A execução não passa por este bloco: ele só documenta o processo.'
              : 'A execução ainda não chegou a este bloco.'}
          </span>
        )}
      </p>
      <RunStepOwner owner={block.owner} onSelectBlock={onSelectBlock} />
      <RunStepOperations operations={operations} />
      <RunStepItems
        items={details?.openItems ?? []}
        progress={details?.progress}
      />
      <RunStepInstances
        instances={details?.instances ?? []}
        progress={details?.progress}
      />
      <RunStepTimers
        dueAts={details?.timerDueAts ?? []}
        withPerson={block.timed === true && details?.waitsPerson === true}
      />
      <RunStepBoundaries boundaries={details?.boundaries ?? []} />
      <RunStepSignals
        waits={details?.signalWaits ?? []}
        subscriptions={details?.signalSubscriptions ?? []}
        onRegister={onRegisterSignal}
      />
      <RunStepMessages
        waits={details?.messageWaits ?? []}
        onRegister={onRegisterMessage}
      />
      <RunStepIncidents waits={details?.incidentWaits ?? []} />
      <RunStepChildren waits={details?.childWaits ?? []} />
      <RunStepActivities waits={details?.activityWaits ?? []} />
      <RunStepCompensations compensations={details?.compensations ?? []} />
      {details ? <RunStepRecords details={details} /> : null}
      <RunStepExceptions
        exceptions={block.exceptions}
        onSelectBlock={onSelectBlock}
      />
      <RunStepConnections
        title="Chega de"
        connections={block.incoming}
        onSelectBlock={onSelectBlock}
      />
      <RunStepConnections
        title="Segue para"
        connections={block.outgoing}
        onSelectBlock={onSelectBlock}
      />
      <RunStepConnections
        title={block.outOfFlow ? 'Lido por' : 'Lê'}
        connections={block.reads}
        onSelectBlock={onSelectBlock}
      />
      <RunStepConnections
        title={block.outOfFlow ? 'Gravado por' : 'Grava'}
        connections={block.writes}
        onSelectBlock={onSelectBlock}
      />
    </aside>
  );
}
