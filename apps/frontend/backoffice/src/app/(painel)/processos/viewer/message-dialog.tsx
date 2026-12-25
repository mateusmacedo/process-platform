import { useState } from 'react';

import { ConfirmModal } from '@/shared/ui/confirm-modal';

import {
  isPayloadComplete,
  PayloadInputs,
  payloadValues,
  type TypedPayload,
} from '../event-payload';
import type { ItemProperty } from '../model/declarations';
import type { MessageRequest, MessageValues } from './use-message';

export interface MessageDialogProps {
  /** A espera que recebe a mensagem; `null` com a janela fechada. */
  readonly request: MessageRequest | null;
  readonly busy: boolean;
  readonly problem: string;
  readonly onConfirm: (values: MessageValues) => Promise<void>;
  readonly onCancel: () => void;
}

/** Quem recebe, em uma frase: a etapa e, quando quem espera é uma borda, o nome dela. */
function receiverText({ wait }: MessageRequest): string {
  return wait.exception === null
    ? wait.stepName
    : `${wait.stepName}, pela borda ${wait.exception.name || 'sem nome'}`;
}

interface MessageFormProps extends Omit<MessageDialogProps, 'request'> {
  readonly request: MessageRequest;
}

/** WHY: sem estrutura, a mensagem vai sem `values`, e não com um objeto vazio, que diria que ela leva dados. */
function valuesOf(
  properties: readonly ItemProperty[],
  typed: TypedPayload,
): MessageValues {
  return properties.length === 0
    ? undefined
    : payloadValues({ properties, typed });
}

/**
 * WHY: o serviço aceita a mensagem sem um campo obrigatório, e o registro não tem volta: a etapa seguiria sem o dado que
 * as seguintes leem. A janela só confirma com eles preenchidos.
 */
function MessageForm({
  request,
  busy,
  problem,
  onConfirm,
  onCancel,
}: Readonly<MessageFormProps>) {
  const [typed, setTyped] = useState<TypedPayload>({});
  const { wait, properties } = request;
  return (
    <ConfirmModal
      visible
      title="Registrar mensagem"
      confirmLabel="Registrar mensagem"
      busy={busy}
      confirmDisabled={!isPayloadComplete({ properties, typed })}
      onConfirm={() => onConfirm(valuesOf(properties, typed))}
      onCancel={onCancel}
    >
      <div className="d-grid gap-2">
        <p className="mb-0">
          A etapa segue quando o processo aplicar a mensagem. Não há como
          desfazer o registro.
        </p>
        <p className="mb-0">
          <span className="fw-semibold">Mensagem: </span>
          {wait.messageName}
        </p>
        <p className="mb-0">
          <span className="fw-semibold">Quem recebe: </span>
          {receiverText(request)}
        </p>
        {properties.length === 0 ? (
          <p className="small text-body-secondary mb-0">
            Esta mensagem não leva dados.
          </p>
        ) : null}
        <PayloadInputs
          properties={properties}
          typed={typed}
          onType={setTyped}
        />
        {problem ? (
          <p role="alert" className="small text-danger mb-0">
            {problem}
          </p>
        ) : null}
      </div>
    </ConfirmModal>
  );
}

/** A janela de registrar uma mensagem numa espera, com um campo por dado da estrutura dela. */
export function MessageDialog({
  request,
  ...props
}: Readonly<MessageDialogProps>) {
  return request === null ? null : <MessageForm {...props} request={request} />;
}
