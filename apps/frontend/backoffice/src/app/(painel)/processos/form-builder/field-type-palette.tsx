import { cilPlus } from '@coreui/icons';
import CIcon from '@coreui/icons-react';
import { useId } from 'react';

import type { FieldType } from '@/shared/process/fields';

import type { BlockKind } from '../model/blocks';
import { fieldTypeOptions } from '../model/step-fields';
import type { FormDrag } from './use-form-drag';

/** O que a pessoa preenche em cada tipo, para escolher sem precisar experimentar. */
const TYPE_HINT: Readonly<Record<FieldType, string>> = {
  text: 'Uma linha de texto',
  'long-text': 'Várias linhas de texto',
  number: 'Um valor numérico',
  date: 'Dia, mês e ano',
  choice: 'Uma opção entre as que você escrever',
  list: 'Vários valores do mesmo tipo',
  checkbox: 'Marcado ou desmarcado',
  group: 'Várias linhas com os mesmos campos, como os sócios de uma empresa',
  file: 'Um documento enviado na tarefa, até 500 KB',
};

export interface FieldTypePaletteProps {
  readonly kind: BlockKind;
  /** A etapa abre uma tarefa por instância. */
  readonly repeated?: boolean;
  readonly drag: FormDrag;
  readonly onInsert: (type: FieldType) => void;
}

/** Os tipos de campo que o bloco aceita: arrastar põe na posição escolhida, e o botão inclui depois do selecionado. */
export function FieldTypePalette({
  kind,
  repeated,
  drag,
  onInsert,
}: Readonly<FieldTypePaletteProps>) {
  const headingId = useId();
  const options = fieldTypeOptions({ kind, repeated, current: 'text' });
  return (
    <section aria-labelledby={headingId}>
      <h3 id={headingId} className="h6 fw-semibold">
        Tipos de campo
      </h3>
      <ul className="form-builder__types list-unstyled mb-0">
        {options.map(({ value, label }) => (
          <li
            key={value}
            className="process-palette-item"
            draggable
            onDragStart={(event) =>
              drag.start({ event, source: { kind: 'type', type: value } })
            }
            onDragEnd={drag.end}
          >
            <span className="flex-grow-1">
              <span className="d-block fw-semibold">{label}</span>
              <span className="d-block small text-body-secondary">
                {TYPE_HINT[value]}
              </span>
            </span>
            <button
              type="button"
              className="btn btn-sm btn-ghost-primary"
              aria-label={`Incluir ${label}`}
              onClick={() => onInsert(value)}
            >
              <CIcon icon={cilPlus} aria-hidden="true" />
            </button>
          </li>
        ))}
      </ul>
    </section>
  );
}
