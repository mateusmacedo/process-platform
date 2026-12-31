import { CButton } from '@coreui/react';
import { useEffect, useId, useRef } from 'react';

import type { TaskField } from '@/shared/api/task-contract';

import type { FieldCheck } from './field-check';
import type { FieldInputValue } from './fields';
import { ScalarFieldInput } from './scalar-field-input';
import type { FieldCheckState } from './use-field-checks';

const CHECKING_TEXT = 'Conferindo na API…';
const ACCEPTED_TEXT = 'Aceito pela API.';
const REFUSED_TEXT = 'A API recusou este valor.';
const UNAVAILABLE_TEXT: Readonly<
  Record<FieldCheck['whenUnavailable'], string>
> = {
  allow:
    'A API não respondeu. Você pode concluir, e o campo fica registrado como não conferido.',
  block:
    'A API não respondeu, e a etapa não conclui sem essa conferência. Tente de novo daqui a pouco.',
};

/** Os estados em que a pessoa pode pedir a conferência de novo. */
const RETRYABLE: ReadonlySet<FieldCheckState['status']> = new Set([
  'unavailable',
  'limited',
  'failed',
]);

interface StatusParams {
  readonly check: FieldCheck;
  readonly state: FieldCheckState | undefined;
}

function statusText({ check, state }: StatusParams): string {
  if (state === undefined) {
    return '';
  }
  if (state.status === 'checking') {
    return CHECKING_TEXT;
  }
  if (state.status === 'accepted') {
    return ACCEPTED_TEXT;
  }
  if (state.status === 'unavailable') {
    return UNAVAILABLE_TEXT[check.whenUnavailable];
  }
  return state.message ?? REFUSED_TEXT;
}

const TONES: Readonly<Record<FieldCheckState['status'], string>> = {
  checking: 'text-body-secondary',
  accepted: 'text-success',
  refused: 'text-danger',
  unavailable: 'text-body-secondary',
  limited: 'text-danger',
  failed: 'text-danger',
};

/**
 * WHY: a conferência começa ao sair do campo, muitas vezes no clique em concluir. Sem a linha reservada, o andamento
 * empurra o botão entre apertar e soltar o mouse, e o clique se perde.
 */
const STATUS_LINE = { minHeight: '1.5em' } as const;

export interface CheckedFieldInputProps {
  readonly field: TaskField;
  readonly value: FieldInputValue | undefined;
  readonly state: FieldCheckState | undefined;
  /** Muda quando o foco deve ir para o campo; 0 sem pedido. */
  readonly focusSignal: number;
  readonly onChange: (value: FieldInputValue) => void;
  /** Saiu do campo. */
  readonly onLeave: () => void;
  readonly onRetry: () => void;
  /** A recusa que a decisão trouxe, mostrada abaixo do campo. */
  readonly error?: string;
  readonly accessibleName?: string;
}

/**
 * Um campo conferido por API: confere ao sair e diz o andamento numa região viva, sem roubar o foco. A recusa marca o
 * campo como inválido e a explicação dele é a desse texto.
 */
export function CheckedFieldInput({
  field,
  value,
  state,
  focusSignal,
  onChange,
  onLeave,
  onRetry,
  error,
  accessibleName,
}: Readonly<CheckedFieldInputProps>) {
  const statusId = useId();
  const box = useRef<HTMLDivElement>(null);
  const { check } = field;

  useEffect(() => {
    if (focusSignal > 0) {
      box.current?.querySelector('input')?.focus();
    }
  }, [focusSignal]);

  return (
    <div ref={box}>
      <ScalarFieldInput
        field={field}
        value={value}
        onChange={onChange}
        onBlur={onLeave}
        error={error}
        accessibleName={accessibleName}
        errorId={state?.status === 'refused' ? statusId : undefined}
      />
      <output
        id={statusId}
        className={`d-block small ${state ? TONES[state.status] : ''}`}
        style={check ? STATUS_LINE : undefined}
      >
        {check ? statusText({ check, state }) : ''}
      </output>
      {state && RETRYABLE.has(state.status) ? (
        <CButton
          type="button"
          color="link"
          size="sm"
          className="p-0"
          aria-label={`Conferir de novo o campo ${field.label}`}
          onClick={onRetry}
        >
          Conferir de novo
        </CButton>
      ) : null}
    </div>
  );
}
