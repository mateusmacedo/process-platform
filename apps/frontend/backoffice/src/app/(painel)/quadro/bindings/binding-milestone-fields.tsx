import { CButton, CFormSelect } from '@coreui/react';
import { useId } from 'react';

import type { BoardLane } from '../model/board';
import type { MilestonesReading } from './use-version-milestones';

const NO_MOVE = '';

interface OwnTextParams {
  readonly record: Readonly<Record<string, string>>;
  readonly key: string;
}

// WHY: o nome do marco é texto livre do desenho; `hasOwn` evita ler `constructor` e afins do protótipo.
function ownText({ record, key }: OwnTextParams): string | undefined {
  return Object.hasOwn(record, key) ? record[key] : undefined;
}

/** A coluna escolhida para um marco; vazia, o marco não move o cartão. */
export interface MilestoneChoice {
  readonly milestone: string;
  readonly columnId: string;
}

export interface BindingMilestoneFieldsProps {
  readonly reading: MilestonesReading;
  readonly onRetry: () => void;
  /** Todas as colunas: o marco pode levar o cartão a qualquer uma, inclusive a de conclusão. */
  readonly lanes: readonly BoardLane[];
  /** A coluna escolhida para cada marco, pelo nome dele. */
  readonly columns: Readonly<Record<string, string>>;
  /** O motivo da recusa de cada marco, pelo nome dele. */
  readonly refusals: Readonly<Record<string, string>>;
  readonly onChange: (choice: MilestoneChoice) => void;
}

/** A coluna de destino de cada marco da versão escolhida; a versão sem marco não mostra campo. */
export function BindingMilestoneFields({
  reading,
  onRetry,
  lanes,
  columns,
  refusals,
  onChange,
}: Readonly<BindingMilestoneFieldsProps>) {
  const id = useId();
  if (reading.kind === 'loading') {
    return (
      <output className="d-block small text-body-secondary">
        Carregando os marcos da versão…
      </output>
    );
  }
  if (reading.kind === 'failed') {
    return (
      <div role="alert" className="small">
        <p className="mb-1">
          Não foi possível ler os marcos da versão. {reading.message}
        </p>
        <CButton
          type="button"
          color="primary"
          variant="outline"
          size="sm"
          onClick={onRetry}
        >
          Tentar de novo
        </CButton>
      </div>
    );
  }
  if (reading.milestones.length === 0) {
    return (
      <p className="small text-body-secondary mb-0">
        A versão escolhida não tem marcos.
      </p>
    );
  }
  return (
    <fieldset className="d-grid gap-1">
      <legend className="small text-body-secondary mb-1">
        Quando o processo chega a um marco, o cartão vai para a coluna
        escolhida.
      </legend>
      {reading.milestones.map((milestone, index) => {
        const refusal = ownText({ record: refusals, key: milestone });
        return (
          <CFormSelect
            key={milestone}
            id={`${id}-${index}`}
            size="sm"
            label={`Marco ${milestone}: coluna de destino`}
            value={ownText({ record: columns, key: milestone }) ?? NO_MOVE}
            invalid={refusal !== undefined}
            feedbackInvalid={refusal}
            onChange={(event) =>
              onChange({ milestone, columnId: event.target.value })
            }
          >
            <option value={NO_MOVE}>Não mover o cartão</option>
            {lanes.map((lane) => (
              <option key={lane.id} value={lane.id}>
                {lane.title}
              </option>
            ))}
          </CFormSelect>
        );
      })}
    </fieldset>
  );
}
