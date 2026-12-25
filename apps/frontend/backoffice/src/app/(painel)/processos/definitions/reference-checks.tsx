import { useId } from 'react';

import { CheckField } from '@/shared/ui/check-field';

export interface ReferenceOption {
  readonly id: string;
  readonly label: string;
}

export interface ReferenceChecksProps {
  readonly legend: string;
  /** O que dizer quando o processo ainda não tem nada a marcar. */
  readonly empty: string;
  readonly options: readonly ReferenceOption[];
  /** Os ids que a definição já refere. */
  readonly chosen: readonly string[];
  /** O nome do que a definição refere e não existe. */
  readonly missingLabel: string;
  readonly readOnly: boolean;
  readonly onToggle: (id: string, included: boolean) => void;
}

/** As definições que outra refere, com as dela marcadas; a referência ao que não existe continua à vista. */
export function ReferenceChecks({
  legend,
  empty,
  options,
  chosen,
  missingLabel,
  readOnly,
  onToggle,
}: Readonly<ReferenceChecksProps>) {
  const baseId = useId();
  const marked = new Set(chosen);
  const known = new Set(options.map(({ id }) => id));
  const missing = [...marked].filter((id) => !known.has(id));
  return (
    <fieldset className="mb-2">
      <legend className="fs-6">{legend}</legend>
      {options.length === 0 ? (
        <p className="small text-body-secondary mb-0">{empty}</p>
      ) : null}
      {options.map(({ id, label }) => (
        <CheckField
          key={id}
          id={`${baseId}-${id}`}
          label={label}
          disabled={readOnly}
          checked={marked.has(id)}
          onChange={(included) => onToggle(id, included)}
        />
      ))}
      {missing.map((id) => (
        <CheckField
          key={id}
          id={`${baseId}-${id}`}
          label={missingLabel}
          disabled={readOnly}
          checked
          onChange={() => onToggle(id, false)}
        />
      ))}
    </fieldset>
  );
}
