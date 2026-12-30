import { CButton, CFormInput } from '@coreui/react';
import { useId, useState } from 'react';
import { useFormGuard } from '@/core/session/use-form-guard';
import { payloadFields } from './event-payload';
import type { Declarations, EventDefinitionType } from './model/declarations';
import { payloadValues, type TypedPayload } from './model/typed-payload';
import { PayloadInputs } from './payload-inputs';

export interface SentEvent {
  readonly key: string;
  readonly values?: Readonly<Record<string, unknown>>;
}

export interface EventAnswerFormProps {
  readonly summary: string;
  readonly inputLabel: string;
  readonly buttonLabel: string;
  readonly color: 'danger' | 'primary';
  readonly type: EventDefinitionType;
  readonly options: readonly string[];
  readonly declarations: Declarations;
  readonly busy: boolean;
  readonly initialKey?: string;
  /** O que dizer sobre a declaração escolhida, antes de mandar; nulo quando não há o que dizer. */
  readonly noteFor?: (key: string) => string | null;
  readonly onSend: (event: SentEvent) => void;
}

/** O que chega de fora numa etapa aberta: qual declaração e os dados que ela leva. */
export function EventAnswerForm({
  summary,
  inputLabel,
  buttonLabel,
  color,
  type,
  options,
  declarations,
  busy,
  initialKey = '',
  noteFor,
  onSend,
}: Readonly<EventAnswerFormProps>) {
  const id = useId();
  const [typedKey, setTypedKey] = useState(initialKey);
  const [typed, setTyped] = useState<TypedPayload>({});
  const [sent, setSent] = useState<readonly [string, TypedPayload]>([
    initialKey,
    {},
  ]);
  useFormGuard({ value: [typedKey, typed], pristine: sent });
  const key = typedKey.trim();
  const fields = payloadFields({ declarations, type, key });
  const note = noteFor?.(key) ?? null;

  function send() {
    const values = payloadValues({ fields, typed });
    setSent([typedKey, typed]);
    onSend({ key, ...(fields.length > 0 && { values }) });
  }

  return (
    <details>
      <summary className="small">{summary}</summary>
      <div className="d-grid gap-2 pt-2">
        <CFormInput
          id={`${id}-key`}
          size="sm"
          label={inputLabel}
          list={`${id}-options`}
          className="font-monospace"
          value={typedKey}
          onChange={(event) => setTypedKey(event.target.value)}
        />
        <datalist id={`${id}-options`}>
          {options.map((option) => (
            <option key={option} value={option} />
          ))}
        </datalist>
        <PayloadInputs fields={fields} typed={typed} onType={setTyped} />
        {note === null ? null : (
          <p className="small text-body-secondary mb-0">{note}</p>
        )}
        <CButton
          size="sm"
          color={color}
          variant="outline"
          type="button"
          disabled={busy || key === ''}
          onClick={send}
        >
          {buttonLabel}
        </CButton>
      </div>
    </details>
  );
}
