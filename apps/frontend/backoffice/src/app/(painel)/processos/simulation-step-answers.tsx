import { CButton } from '@coreui/react';

import { InstancesLeaveNote } from '@/shared/process/instances-leave-note';

import type { Declarations } from './model/declarations';
import { filledValues, noteOf } from './simulation-answers';
import { BoundaryTimers } from './simulation-boundary-timers';
import type { AwaitedMessage, MessageDelivery } from './simulation-delivery';
import {
  ActivityFailure,
  ChildEscalation,
  MessageArrival,
  SignalArrival,
} from './simulation-event-answers';
import {
  ManyChoices,
  PersonActions,
  type PersonAnswerProps,
} from './simulation-person-answers';

export interface StepAnswersProps extends PersonAnswerProps {
  /**
   * O prazo de atendimento da etapa de uma pessoa vence pela saída "Prazo expirado"; é falso quando o desenho manda
   * abrir uma intervenção ou reatribuir, que a simulação não faz e recusa. Sem ele, vale verdadeiro.
   */
  readonly expiresByExit?: boolean;
  /** As declarações do processo, de onde vêm os códigos, os nomes e as cargas do que chega de fora. */
  readonly declarations: Declarations;
  /** Os sinais que a etapa escuta agora; `null` é a escuta de qualquer sinal. */
  readonly listened: readonly (string | null)[];
  /** As mensagens declaradas que a etapa espera agora. */
  readonly awaited: readonly AwaitedMessage[];
  /** Como entregar a mensagem que alcança também outras etapas abertas. */
  readonly delivery?: MessageDelivery;
}

type DeadlineProps = Pick<
  StepAnswersProps,
  'open' | 'busy' | 'onAct' | 'expiresByExit'
>;

/**
 * O tempo vence a etapa: o temporizador, a espera com prazo e a etapa de uma pessoa com prazo de atendimento (a tarefa
 * humana e a aprovação, que seguem pela saída "Prazo expirado", a não ser que o desenho abra intervenção ou reatribua).
 */
function deadlineApplies(props: Readonly<DeadlineProps>): boolean {
  const { open, expiresByExit = true } = props;
  if (open.waiting === 'time') {
    return true;
  }
  if (open.waiting === 'message') {
    return open.times.deadline !== null;
  }
  return (
    open.waiting === 'person' && open.times.dueIn !== null && expiresByExit
  );
}

/** "Prazo vencido": a simulação segue como se o tempo da etapa tivesse acabado. */
function DeadlineAction(props: Readonly<DeadlineProps>) {
  const { open, busy, onAct } = props;
  if (!deadlineApplies(props)) {
    return null;
  }
  return (
    <CButton
      size="sm"
      color="primary"
      variant="outline"
      type="button"
      disabled={busy}
      onClick={() =>
        onAct({ type: 'deadline', step: open.step, token: open.token })
      }
    >
      Prazo vencido
    </CButton>
  );
}

/**
 * O que a etapa espera de fora: o resultado de uma atividade ou o evento da espera.
 *
 * WHY: a etapa que espera uma mensagem declarada só é resolvida com o nome dela; o serviço recusa a resposta sem nome.
 */
function SignalActions({
  open,
  busy,
  blocked,
  onAct,
  values,
  awaited,
}: Readonly<StepAnswersProps>) {
  const base = { step: open.step, token: open.token };
  const awaitsByName = awaited.some((wait) => wait.exception === null);
  return (
    <>
      {open.waiting === 'activity' ? (
        <CButton
          size="sm"
          color="primary"
          type="button"
          disabled={busy || blocked}
          onClick={() =>
            onAct({
              type: 'activity-result',
              ...base,
              values: filledValues(values),
            })
          }
        >
          Informar o resultado
        </CButton>
      ) : null}
      {open.waiting === 'message' && !awaitsByName ? (
        <CButton
          size="sm"
          color="primary"
          type="button"
          disabled={busy}
          onClick={() => onAct({ type: 'message', ...base })}
        >
          Mensagem recebida
        </CButton>
      ) : null}
    </>
  );
}

function StepActions(props: Readonly<StepAnswersProps>) {
  const { open, busy, onAct, note } = props;
  return (
    <div className="d-flex flex-wrap gap-2">
      {open.waiting === 'person' ? <PersonActions {...props} /> : null}
      {open.waiting === 'person' ? null : <SignalActions {...props} />}
      <DeadlineAction
        open={open}
        busy={busy}
        onAct={onAct}
        expiresByExit={props.expiresByExit}
      />
      {open.exceptions.map((exception) => (
        <CButton
          key={exception.id}
          size="sm"
          color="danger"
          variant="outline"
          type="button"
          disabled={busy}
          onClick={() =>
            onAct({
              type: 'raise',
              step: open.step,
              token: open.token,
              exception: exception.id,
              note: noteOf(note),
            })
          }
        >
          {`Acionar evento de borda: ${exception.name}`}
        </CButton>
      ))}
    </div>
  );
}

/** O que se pode responder à etapa aberta, conforme o que ela espera: uma pessoa, o tempo ou algo de fora. */
export function StepAnswers(props: Readonly<StepAnswersProps>) {
  const { open, busy, onAct, declarations, listened, awaited, delivery } =
    props;
  return (
    <>
      <StepActions {...props} />
      <InstancesLeaveNote
        instance={open.repetition}
        exceptions={open.exceptions}
      />
      <BoundaryTimers open={open} busy={busy} onAct={onAct} />
      {open.waiting === 'activity' ? (
        <ActivityFailure
          open={open}
          busy={busy}
          declarations={declarations}
          onAct={onAct}
        />
      ) : null}
      {open.kind === 'subprocess' && open.state === 'pending' ? (
        <ChildEscalation
          open={open}
          busy={busy}
          declarations={declarations}
          onAct={onAct}
        />
      ) : null}
      {listened.length > 0 ? (
        <SignalArrival
          open={open}
          busy={busy}
          declarations={declarations}
          listened={listened}
          onAct={onAct}
        />
      ) : null}
      {awaited.length > 0 ? (
        <MessageArrival
          open={open}
          busy={busy}
          declarations={declarations}
          awaited={awaited}
          delivery={delivery}
          onAct={onAct}
        />
      ) : null}
      {open.waiting === 'person' &&
      open.resolution === 'choose' &&
      open.multiple ? (
        <ManyChoices {...props} />
      ) : null}
    </>
  );
}
