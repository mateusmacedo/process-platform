import { CButton } from '@coreui/react';
import { useId } from 'react';

import {
  parseRetention,
  RETENTION_LIMITS,
  type RetentionUnit,
  writeRetention,
} from '@/shared/process/message-retention';
import { CheckField } from '@/shared/ui/check-field';

import type { Duration } from '../model/blocks';
import { DurationInput } from '../properties/time-inputs';

/** O prazo com que a retenção começa quando a pessoa a liga. */
const DEFAULT_RETENTION = 'PT24H';

function isRetentionUnit(unit: string): unit is RetentionUnit {
  return Object.hasOwn(RETENTION_LIMITS, unit);
}

export interface RetentionFieldProps {
  /** O prazo gravado, em ISO 8601; sem ele, a mensagem não é guardada. */
  readonly retention: string | undefined;
  readonly readOnly: boolean;
  readonly onChange: (retention: string | undefined) => void;
}

/** Por quanto tempo a mensagem que ninguém espera ainda fica guardada, de 1 minuto a 30 dias. */
export function RetentionField({
  retention,
  readOnly,
  onChange,
}: Readonly<RetentionFieldProps>) {
  const checkId = useId();
  const helpId = useId();
  const time = retention === undefined ? null : parseRetention(retention);

  function write({ amount, unit }: Duration) {
    if (isRetentionUnit(unit)) {
      onChange(writeRetention({ amount, unit }));
    }
  }

  return (
    <div className="mb-2">
      <CheckField
        id={checkId}
        label="Guardar a mensagem que chega antes da espera"
        describedBy={helpId}
        disabled={readOnly}
        checked={retention !== undefined}
        onChange={(kept) => onChange(kept ? DEFAULT_RETENTION : undefined)}
      />
      <div id={helpId} className="form-text mb-2">
        A mensagem que chega antes de alguém esperar por ela fica guardada por
        esse prazo, de 1 minuto a 30 dias, e é entregue quando a espera abrir.
        Na que um processo envia, vale o prazo de quem a envia; na que vem de
        uma integração, o de quem a espera.
      </div>
      {time === null ? null : (
        <DurationInput
          label="Prazo de retenção"
          value={time}
          limits={RETENTION_LIMITS}
          disabled={readOnly}
          onChange={write}
        />
      )}
      {retention !== undefined && time === null ? (
        <p className="small text-danger mb-0">
          {`O prazo gravado, "${retention}", não serve. `}
          {readOnly ? null : (
            <CButton
              color="link"
              size="sm"
              className="p-0"
              onClick={() => onChange(DEFAULT_RETENTION)}
            >
              Usar 24 horas
            </CButton>
          )}
        </p>
      ) : null}
    </div>
  );
}
