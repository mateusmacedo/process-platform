import {
  CFormFeedback,
  CFormInput,
  CFormLabel,
  CFormSelect,
  CFormSwitch,
  CInputGroup,
} from '@coreui/react';
import { useId, useState } from 'react';

import type { Duration, DurationUnit } from '../model/blocks';
import {
  DEFAULT_DURATION,
  DURATION_UNITS,
  MAX_DURATION_AMOUNT,
} from '../model/fields';

function isUnit(value: string): value is DurationUnit {
  return DURATION_UNITS.some((entry) => entry.unit === value);
}

interface AmountParams {
  readonly text: string;
  readonly max: number;
}

function parseAmount({ text, max }: AmountParams): number | null {
  if (!/^\d+$/.test(text)) {
    return null;
  }
  const amount = Number(text);
  return amount >= 1 && amount <= max ? amount : null;
}

/** As unidades que o campo oferece e o maior número em cada uma. */
export type DurationLimits = Readonly<Partial<Record<DurationUnit, number>>>;

const DEFAULT_LIMITS: DurationLimits = {
  minutes: MAX_DURATION_AMOUNT,
  hours: MAX_DURATION_AMOUNT,
  days: MAX_DURATION_AMOUNT,
  weeks: MAX_DURATION_AMOUNT,
};

export interface DurationInputProps {
  readonly label: string;
  readonly value: Duration;
  /** Sem ele, todas as unidades, até 999. */
  readonly limits?: DurationLimits;
  readonly disabled?: boolean;
  readonly onChange: (value: Duration) => void;
}

/**
 * Duração como quantidade inteira e unidade de relógio. O que o usuário digita fica no campo até virar um número
 * válido; só então chega ao processo, então o processo nunca guarda uma duração inválida.
 */
export function DurationInput({
  label,
  value,
  limits = DEFAULT_LIMITS,
  disabled,
  onChange,
}: Readonly<DurationInputProps>) {
  const amountId = useId();
  const feedbackId = useId();
  const [draft, setDraft] = useState<string | null>(null);
  const shown = draft ?? String(value.amount);
  const max = limits[value.unit] ?? MAX_DURATION_AMOUNT;
  const invalid = draft !== null && parseAmount({ text: draft, max }) === null;

  function chooseUnit(unit: DurationUnit) {
    const amount = Math.min(value.amount, limits[unit] ?? MAX_DURATION_AMOUNT);
    onChange({ amount, unit });
  }

  return (
    <div className="mb-3">
      <CFormLabel htmlFor={amountId}>{label}</CFormLabel>
      <CInputGroup>
        <CFormInput
          id={amountId}
          type="number"
          inputMode="numeric"
          min={1}
          max={max}
          step={1}
          value={shown}
          disabled={disabled}
          invalid={invalid}
          aria-describedby={invalid ? feedbackId : undefined}
          onChange={(event) => {
            const amount = parseAmount({ text: event.target.value, max });
            if (amount === null) {
              setDraft(event.target.value);
              return;
            }
            setDraft(null);
            onChange({ ...value, amount });
          }}
          onBlur={() => setDraft(null)}
        />
        <CFormSelect
          aria-label={`Unidade de ${label.toLowerCase()}`}
          value={value.unit}
          disabled={disabled}
          onChange={(event) => {
            if (isUnit(event.target.value)) {
              chooseUnit(event.target.value);
            }
          }}
        >
          {DURATION_UNITS.filter(({ unit }) => unit in limits).map((entry) => (
            <option key={entry.unit} value={entry.unit}>
              {entry.plural}
            </option>
          ))}
        </CFormSelect>
      </CInputGroup>
      {invalid ? (
        <CFormFeedback invalid id={feedbackId} className="d-block">
          Use um número inteiro de 1 a {max}.
        </CFormFeedback>
      ) : null}
    </div>
  );
}

export interface OptionalDurationProps {
  /** Texto da chave, como "Tem prazo". */
  readonly toggleLabel: string;
  readonly label: string;
  readonly value: Duration | undefined;
  readonly onChange: (value: Duration | undefined) => void;
}

/** Duração que pode não existir: a chave liga com uma hora e desliga apagando o valor. */
export function OptionalDuration({
  toggleLabel,
  label,
  value,
  onChange,
}: Readonly<OptionalDurationProps>) {
  const switchId = useId();
  return (
    <>
      <CFormSwitch
        id={switchId}
        className="mb-2"
        label={toggleLabel}
        checked={value !== undefined}
        onChange={(event) =>
          onChange(event.target.checked ? DEFAULT_DURATION : undefined)
        }
      />
      {value === undefined ? null : (
        <DurationInput label={label} value={value} onChange={onChange} />
      )}
    </>
  );
}
