import { CFormInput } from '@coreui/react';
import { useId, useState } from 'react';
import { useFormGuard } from '@/core/session/use-form-guard';
import { ConfirmModal } from '@/shared/ui/confirm-modal';
import type { SignalWait } from './signal-wait';

const EVENT_NAME_MAX_LENGTH = 500;

export interface SignalDialogProps {
  /** A etapa que recebe o sinal; `null` com a janela fechada. */
  readonly wait: SignalWait | null;
  readonly busy: boolean;
  readonly problem: string;
  readonly onConfirm: (eventName: string) => Promise<void>;
  readonly onCancel: () => void;
}

interface SignalFormProps extends Omit<SignalDialogProps, 'wait'> {
  readonly wait: SignalWait;
}

/** O formulário da janela: o evento que a etapa espera, que só se digita quando o nó não o define. */
function SignalForm({
  wait,
  busy,
  problem,
  onConfirm,
  onCancel,
}: Readonly<SignalFormProps>) {
  const eventId = useId();
  const [typed, setTyped] = useState('');
  useFormGuard({ value: typed, pristine: '' });
  const defined = wait.eventName !== undefined;
  const eventName = (wait.eventName ?? typed).trim();
  return (
    <ConfirmModal
      visible
      title="Registrar sinal"
      confirmLabel="Registrar sinal"
      busy={busy}
      confirmDisabled={eventName === ''}
      onConfirm={() => onConfirm(eventName)}
      onCancel={onCancel}
    >
      <div className="d-grid gap-2">
        <p className="mb-0">
          A etapa segue quando o processo aplicar o sinal. Não há como desfazer
          o registro.
        </p>
        {defined ? (
          <p className="mb-0">
            <span className="fw-semibold">Evento esperado: </span>
            {wait.eventName}
          </p>
        ) : (
          <CFormInput
            id={eventId}
            label="Nome do evento"
            text="O nó não define o evento: informe o que a etapa espera."
            maxLength={EVENT_NAME_MAX_LENGTH}
            required
            value={typed}
            onChange={(event) => setTyped(event.target.value)}
          />
        )}
        {problem ? (
          <p role="alert" className="small text-danger mb-0">
            {problem}
          </p>
        ) : null}
      </div>
    </ConfirmModal>
  );
}

/** A janela de registrar o sinal de uma etapa que espera um evento; só existe com a etapa escolhida. */
export function SignalDialog(props: Readonly<SignalDialogProps>) {
  const { wait } = props;
  if (wait === null) {
    return null;
  }
  return <SignalForm key={wait.activationId} {...props} wait={wait} />;
}
