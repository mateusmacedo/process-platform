import { CButton } from '@coreui/react';

import type { RunActivation } from '@/shared/api/run-contract';
import type { IncidentData } from '@/shared/api/run-incident-contract';
import { activityRunningText } from '@/shared/process/activity-text';
import { ChildWaitFacts } from '@/shared/process/child-wait';
import {
  IncidentWaitFacts,
  incidentWaitOf,
} from '@/shared/process/incident-wait';
import {
  type MessageWait,
  MessageWaitFacts,
  messageWaitKey,
} from '@/shared/process/message-wait';
import { ProcessMoment } from '@/shared/process/process-moment';
import {
  type SignalWait,
  SignalWaitFacts,
  signalWaitOf,
} from '@/shared/process/signal-wait';

function milestoneText(activation: RunActivation): string {
  const milestone = activation.milestone ?? activation.stepName;
  return `Esperando o quadro levar o cartão ao marco "${milestone}".`;
}

interface StepWaitNoteProps {
  readonly activation: RunActivation;
  /** Os incidentes abertos da execução, que dão a causa da etapa parada; vazio enquanto não foram lidos. */
  readonly incidents?: readonly IncidentData[];
  /** As mensagens que a etapa espera, por ela mesma e pelas bordas; sem elas, nenhuma. */
  readonly messageWaits?: readonly MessageWait[];
  /** Abre o registro do sinal da etapa; sem ele (sem permissão ou execução em cancelamento), a etapa não oferece o registro. */
  readonly onSignal?: (wait: SignalWait) => void;
}

/**
 * O que a etapa que não espera uma pessoa está esperando: o marco, o vencimento do temporizador, o sinal (com o botão
 * de registrá-lo, para quem pode), a mensagem (o registro dela, que pede os dados, fica no diagrama), o incidente (com o caminho para a tela das intervenções), a execução filha (com o
 * caminho até ela), a atividade automática em execução (sem botão: ela termina sozinha) ou, no sinal que o serviço não
 * identificou, só a espera.
 */
export function StepWaitNote({
  activation,
  incidents = [],
  messageWaits = [],
  onSignal,
}: Readonly<StepWaitNoteProps>) {
  if (activation.waiting === 'milestone') {
    return (
      <p className="text-body-secondary mb-0">{milestoneText(activation)}</p>
    );
  }
  if (activation.waiting === 'time') {
    return (
      <p className="text-body-secondary mb-0">
        Temporizador
        {activation.dueAt ? (
          <>
            {' · Vence em '}
            <ProcessMoment at={activation.dueAt} />
          </>
        ) : null}
      </p>
    );
  }
  if (activation.waiting === 'incident') {
    return (
      <IncidentWaitFacts
        wait={incidentWaitOf(activation, incidents)}
        className="mb-0"
      />
    );
  }
  if (activation.waiting === 'child') {
    return <ChildWaitFacts activation={activation} className="mb-0" />;
  }
  if (activation.waiting === 'activity') {
    return (
      <p className="text-body-secondary mb-0">
        {activityRunningText(activation)}
      </p>
    );
  }
  if (activation.waiting === 'message' && messageWaits.length > 0) {
    return (
      <>
        {messageWaits.map((message) => (
          <MessageWaitFacts
            key={messageWaitKey(message)}
            wait={message}
            className="text-body-secondary mb-0"
          />
        ))}
      </>
    );
  }
  const wait = signalWaitOf(activation);
  if (wait !== null) {
    return (
      <>
        <SignalWaitFacts wait={wait} className="text-body-secondary mb-1" />
        {onSignal ? (
          <CButton
            size="sm"
            color="primary"
            variant="outline"
            onClick={() => onSignal(wait)}
          >
            Registrar sinal
          </CButton>
        ) : null}
      </>
    );
  }
  return <p className="text-body-secondary mb-0">Etapa em espera.</p>;
}
