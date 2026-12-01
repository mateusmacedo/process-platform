import { cilFolder } from '@coreui/icons';
import CIcon from '@coreui/icons-react';
import {
  CButton,
  CDropdown,
  CDropdownDivider,
  CDropdownMenu,
  CDropdownToggle,
} from '@coreui/react';
import { useId } from 'react';
import { CheckField } from '@/shared/ui/check-field';

import type { BoardCardType } from '../model/board';
import { DEFAULT_CARD_TYPE_NAME } from '../model/card-types';
import { DEFAULT_TYPE_KEY } from '../model/search';

export interface TypeFilterProps {
  readonly types: readonly BoardCardType[];
  /** Tipos escolhidos, com a chave vazia para o tipo padrão. */
  readonly selected: ReadonlySet<string>;
  readonly onToggle: (typeKey: string) => void;
  readonly onClear: () => void;
  readonly onManage: () => void;
}

/** Filtro por tipo de card: mostra os cards de qualquer um dos tipos marcados. Também leva ao catálogo de tipos. */
export function TypeFilter({
  types,
  selected,
  onToggle,
  onClear,
  onManage,
}: Readonly<TypeFilterProps>) {
  const id = useId();
  const options = [
    { key: DEFAULT_TYPE_KEY, name: DEFAULT_CARD_TYPE_NAME, color: undefined },
    ...types.map((type) => ({
      key: type.id,
      name: type.name,
      color: type.color,
    })),
  ];
  return (
    <CDropdown autoClose="outside">
      <CDropdownToggle
        color="secondary"
        variant="outline"
        size="sm"
        data-board-types=""
      >
        <CIcon icon={cilFolder} aria-hidden="true" className="me-1" />
        Tipos
        {selected.size > 0 ? (
          <span className="badge text-bg-primary ms-1">
            {selected.size}
            <span className="visually-hidden"> no filtro</span>
          </span>
        ) : null}
      </CDropdownToggle>
      <CDropdownMenu className="p-2 kanban-label-filter">
        <fieldset>
          <legend className="small text-body-secondary mb-1">
            Mostrar cards do tipo
          </legend>
          {options.map((option) => (
            <CheckField
              key={option.key || 'default'}
              id={`${id}-${option.key || 'default'}`}
              label={
                option.color ? (
                  <span
                    className={`badge rounded-pill text-bg-${option.color}`}
                  >
                    {option.name}
                  </span>
                ) : (
                  option.name
                )
              }
              checked={selected.has(option.key)}
              onChange={() => onToggle(option.key)}
            />
          ))}
        </fieldset>
        <CDropdownDivider />
        <div className="d-grid gap-1">
          <CButton
            type="button"
            color="secondary"
            variant="ghost"
            size="sm"
            disabled={selected.size === 0}
            onClick={onClear}
          >
            Limpar filtro
          </CButton>
          <CButton
            type="button"
            color="secondary"
            variant="ghost"
            size="sm"
            onClick={onManage}
          >
            Gerenciar tipos
          </CButton>
        </div>
      </CDropdownMenu>
    </CDropdown>
  );
}
