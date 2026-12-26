import { CFormFeedback, CFormInput } from '@coreui/react';
import { useId, useState } from 'react';

import { CheckField } from '@/shared/ui/check-field';

import { MAX_CYCLE_TIMES } from '../model/timer-definition';

function readTimes(text: string): number | null {
  const times = /^\d{1,6}$/.test(text) ? Number(text) : 0;
  return times >= 1 ? times : null;
}

interface TimesInputProps {
  readonly value: number;
  readonly onChange: (times: number) => void;
}

/** O total de vezes da repetição; o que ainda não é um número válido fica só no campo. */
function TimesInput({ value, onChange }: Readonly<TimesInputProps>) {
  const id = useId();
  const feedbackId = useId();
  const [draft, setDraft] = useState<string | null>(null);
  const invalid = draft !== null;
  return (
    <div className="mb-3">
      <CFormInput
        id={id}
        type="number"
        inputMode="numeric"
        label="Número de vezes"
        min={1}
        max={MAX_CYCLE_TIMES}
        step={1}
        value={draft ?? String(value)}
        invalid={invalid}
        aria-describedby={invalid ? feedbackId : undefined}
        onChange={(event) => {
          const times = readTimes(event.target.value);
          setDraft(times === null ? event.target.value : null);
          if (times !== null) {
            onChange(times);
          }
        }}
        onBlur={() => setDraft(null)}
      />
      {invalid ? (
        <CFormFeedback invalid id={feedbackId} className="d-block">
          Use um número inteiro de 1 a {MAX_CYCLE_TIMES}.
        </CFormFeedback>
      ) : null}
    </div>
  );
}

const STARTING_TIMES = 3;

export interface RepetitionLimitProps {
  /** Sem ele, a repetição não acaba. */
  readonly times: number | undefined;
  readonly onChange: (times: number | undefined) => void;
}

/** Quantas vezes a repetição ocorre, quando ela tem um fim. */
export function RepetitionLimit({
  times,
  onChange,
}: Readonly<RepetitionLimitProps>) {
  const limitId = useId();
  return (
    <>
      <CheckField
        id={limitId}
        className="mb-2"
        label="Parar depois de um número de vezes"
        checked={times !== undefined}
        onChange={(checked) => onChange(checked ? STARTING_TIMES : undefined)}
      />
      {times === undefined ? null : (
        <TimesInput value={times} onChange={onChange} />
      )}
    </>
  );
}
