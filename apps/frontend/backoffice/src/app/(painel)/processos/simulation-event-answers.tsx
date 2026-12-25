import type {
  OpenStep,
  SimulationAnswer,
} from '@/shared/api/process-simulation-contract';

import { declaredKeys } from './event-payload';
import type { Declarations } from './model/declarations';
import {
  type AwaitedMessage,
  type MessageDelivery,
  recipientText,
} from './simulation-delivery';
import { EventAnswerForm, type SentEvent } from './simulation-event-form';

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

export interface MessageArrivalProps extends EventAnswerProps {
  readonly awaited: readonly AwaitedMessage[];
  /** Sem ela, a mensagem vai só à etapa em que foi informada. */
  readonly delivery?: MessageDelivery;
}

/**
 * Uma mensagem declarada que chega a uma etapa que a espera, com os dados dela. A que casa por uma chave calculada pelos
 * dados do processo chega junto às outras etapas que a esperam, e a tela diz quais são.
 */
export function MessageArrival({
  open,
  busy,
  declarations,
  awaited,
  delivery,
  onAct,
}: Readonly<MessageArrivalProps>) {
  const options = [...new Set(awaited.map((wait) => wait.messageName))];

  function reachNote(messageName: string): string | null {
    const recipients = delivery?.recipientsOf(messageName) ?? [];
    return recipients.length > 1
      ? `Pelos dados do processo, a mensagem chega a todas estas esperas: ${recipients.map(recipientText).join('; ')}.`
      : null;
  }

  function send({ key, values }: SentEvent) {
    const answerTo = ({ step, token }: OpenStep): SimulationAnswer => ({
      type: 'message-received',
      step,
      token,
      message: key,
      ...(values && { values }),
    });
    const others = (delivery?.recipientsOf(key) ?? []).filter(
      ({ token }) => token !== open.token,
    );
    if (delivery === undefined || others.length === 0) {
      onAct(answerTo(open));
      return;
    }
    delivery.deliver([open, ...others].map(answerTo));
  }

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
      noteFor={reachNote}
      onSend={send}
    />
  );
}
