import type {
  OpenStep,
  SimulationAnswer,
} from '@/shared/api/process-simulation-contract';
import type { MessageWaitEffect } from '@/shared/api/process-simulation-event-contract';

import { declaredKeys } from './event-payload';
import type { Declarations } from './model/declarations';
import { EventAnswerForm } from './simulation-event-form';

export interface EventAnswerProps {
  readonly open: OpenStep;
  readonly busy: boolean;
  readonly declarations: Declarations;
  readonly onAct: (answer: SimulationAnswer) => void;
}

/** A falha definitiva da atividade: o código que a borda captura e os dados que o erro leva. */
export function ActivityFailure({
  open,
  busy,
  declarations,
  onAct,
}: Readonly<EventAnswerProps>) {
  return (
    <EventAnswerForm
      summary="Falha da atividade"
      inputLabel="Código da falha"
      buttonLabel="Informar falha"
      color="danger"
      type="error"
      options={declaredKeys({ declarations, type: 'error' })}
      declarations={declarations}
      busy={busy}
      onSend={({ key, values }) =>
        onAct({
          type: 'activity-failed',
          step: open.step,
          token: open.token,
          code: key,
          ...(values && { values }),
        })
      }
    />
  );
}

/** A escalação que o processo chamado lança enquanto segue em andamento. */
export function ChildEscalation({
  open,
  busy,
  declarations,
  onAct,
}: Readonly<EventAnswerProps>) {
  return (
    <EventAnswerForm
      summary="Escalação do processo chamado"
      inputLabel="Código da escalação"
      buttonLabel="Informar escalação"
      color="primary"
      type="escalation"
      options={declaredKeys({ declarations, type: 'escalation' })}
      declarations={declarations}
      busy={busy}
      onSend={({ key, values }) =>
        onAct({
          type: 'child-escalated',
          step: open.step,
          token: open.token,
          code: key,
          ...(values && { values }),
        })
      }
    />
  );
}

export interface SignalArrivalProps extends EventAnswerProps {
  /** Os nomes que a etapa escuta; `null` é a escuta de qualquer sinal. */
  readonly listened: readonly (string | null)[];
}

/** Um sinal que chega a uma etapa que o escuta. */
export function SignalArrival({
  open,
  busy,
  declarations,
  listened,
  onAct,
}: Readonly<SignalArrivalProps>) {
  const named = listened.filter((name) => name !== null);
  const options = listened.includes(null)
    ? [
        ...new Set([
          ...named,
          ...declaredKeys({ declarations, type: 'signal' }),
        ]),
      ]
    : named;
  return (
    <EventAnswerForm
      summary="Sinal recebido"
      inputLabel="Nome do sinal"
      buttonLabel="Informar sinal"
      color="primary"
      type="signal"
      options={options}
      initialKey={options.length === 1 ? options[0] : ''}
      declarations={declarations}
      busy={busy}
      onSend={({ key, values }) =>
        onAct({
          type: 'signal-received',
          step: open.step,
          token: open.token,
          signal: key,
          ...(values && { values }),
        })
      }
    />
  );
}

/** Uma mensagem que a etapa aberta espera, por ela mesma ou por uma borda. */
export type AwaitedMessage = Pick<
  MessageWaitEffect,
  'exception' | 'messageName'
>;

export interface MessageArrivalProps extends EventAnswerProps {
  readonly awaited: readonly AwaitedMessage[];
}

/** Uma mensagem declarada que chega a uma etapa que a espera, com os dados dela. */
export function MessageArrival({
  open,
  busy,
  declarations,
  awaited,
  onAct,
}: Readonly<MessageArrivalProps>) {
  const options = [...new Set(awaited.map((wait) => wait.messageName))];
  return (
    <EventAnswerForm
      summary="Mensagem recebida"
      inputLabel="Nome da mensagem"
      buttonLabel="Informar mensagem"
      color="primary"
      type="message"
      options={options}
      initialKey={options.length === 1 ? options[0] : ''}
      declarations={declarations}
      busy={busy}
      onSend={({ key, values }) =>
        onAct({
          type: 'message-received',
          step: open.step,
          token: open.token,
          message: key,
          ...(values && { values }),
        })
      }
    />
  );
}
