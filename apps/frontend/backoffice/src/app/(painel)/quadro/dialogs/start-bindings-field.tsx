import { cilTrash } from '@coreui/icons';
import CIcon from '@coreui/icons-react';
import { CButton } from '@coreui/react';
import { useState } from 'react';

import type {
  BoardCardType,
  BoardLane,
  BoardStartBinding,
} from '../model/board';
import { bindingText } from '../model/start-bindings';
import { BindingGuards } from './binding-guards';
import { BindingMilestones } from './binding-milestones';
import { NewBindingForm } from './new-binding-form';

export interface StartBindingsFieldProps {
  /** Todas as colunas do quadro. */
  readonly lanes: readonly BoardLane[];
  readonly doneLaneId: string;
  readonly cardTypes: readonly BoardCardType[];
  readonly bindings: readonly BoardStartBinding[];
  readonly onChange: (bindings: readonly BoardStartBinding[]) => void;
}

/**
 * Inícios automáticos de processo do quadro: o card do tipo escolhido que uma pessoa põe na coluna, e que não tem
 * processo em andamento, começa o processo. A coluna de conclusão não entra.
 *
 * NOTE: o vínculo da coluna que acabou de virar a de conclusão sai da lista (`shown`); ao salvar, ele sai do quadro.
 */
export function StartBindingsField({
  lanes,
  doneLaneId,
  cardTypes,
  bindings,
  onChange,
}: Readonly<StartBindingsFieldProps>) {
  const [adding, setAdding] = useState(false);
  const startLanes = lanes.filter((lane) => lane.id !== doneLaneId);
  const board = { lanes, config: { keyPrefix: '', cardTypes } };
  const shown = bindings.filter((binding) => binding.laneId !== doneLaneId);

  function replace(changed: BoardStartBinding) {
    onChange(bindings.map((item) => (item.id === changed.id ? changed : item)));
  }

  return (
    <fieldset>
      <legend className="fs-6 fw-semibold">
        Início automático de processo
      </legend>
      <p className="small text-body-secondary mb-2">
        O card que uma pessoa põe na coluna, e que não tem processo em
        andamento, começa o processo escolhido. Movimento feito por regra do
        quadro não inicia, e a coluna de conclusão não entra. Abaixo de cada
        início ficam a coluna para onde cada marco do processo leva o card e as
        colunas protegidas.
      </p>
      {shown.length === 0 ? (
        <p className="small mb-2">Nenhum início automático.</p>
      ) : (
        <ul className="list-unstyled d-grid gap-1 small mb-2">
          {shown.map((binding) => {
            const text = bindingText({ board, binding });
            return (
              <li key={binding.id}>
                <div className="d-flex align-items-center gap-2">
                  <span className="me-auto">{text}</span>
                  <CButton
                    type="button"
                    color="danger"
                    variant="ghost"
                    size="sm"
                    aria-label={`Tirar o início automático: ${text}`}
                    onClick={() =>
                      onChange(
                        bindings.filter((item) => item.id !== binding.id),
                      )
                    }
                  >
                    <CIcon icon={cilTrash} aria-hidden="true" />
                  </CButton>
                </div>
                <BindingMilestones
                  binding={binding}
                  lanes={lanes}
                  onChange={replace}
                />
                <BindingGuards
                  binding={binding}
                  lanes={lanes}
                  onChange={replace}
                />
              </li>
            );
          })}
        </ul>
      )}
      {adding ? (
        <NewBindingForm
          lanes={startLanes}
          cardTypes={cardTypes}
          bindings={shown}
          onAdd={(binding) => {
            onChange([...shown, binding]);
            setAdding(false);
          }}
          onCancel={() => setAdding(false)}
        />
      ) : (
        <CButton
          type="button"
          color="secondary"
          variant="outline"
          size="sm"
          onClick={() => setAdding(true)}
        >
          Adicionar início automático
        </CButton>
      )}
    </fieldset>
  );
}
