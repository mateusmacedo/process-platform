import { cilPlus } from '@coreui/icons';
import CIcon from '@coreui/icons-react';
import { CButton } from '@coreui/react';

import { numberedName } from '../model/declaration-edits';
import type { ItemProperty } from '../model/declarations';
import { type PropertyChange, PropertyFields } from './property-fields';

export interface ItemStructureFieldsProps {
  readonly properties: readonly ItemProperty[];
  readonly readOnly: boolean;
  readonly onWrite: (
    properties: readonly ItemProperty[],
    typing?: string,
  ) => void;
}

/** Os campos da estrutura do item, com o campo novo no fim. */
export function ItemStructureFields({
  properties,
  readOnly,
  onWrite,
}: Readonly<ItemStructureFieldsProps>) {
  const names = new Set(properties.map((property) => property.name));

  // WHY: a posição, e não o nome, identifica o campo, porque renomear troca o nome e o campo não pode perder o foco.
  const rows: { readonly position: number; readonly property: ItemProperty }[] =
    [];
  for (const property of properties) {
    rows.push({ position: rows.length, property });
  }

  function change(position: number, { property, typing }: PropertyChange) {
    const next = properties.map((current, index) =>
      index === position ? property : current,
    );
    onWrite(next, typing && `${position}:${typing}`);
  }

  function add() {
    const name = numberedName({ base: 'campo', taken: names });
    const property: ItemProperty = {
      name,
      title: '',
      type: 'text',
      options: [],
      required: false,
    };
    onWrite([...properties, property]);
  }

  return (
    <fieldset className="mb-2">
      <legend className="fs-6 fw-semibold">Campos da estrutura</legend>
      {properties.length === 0 ? (
        <p className="small text-body-secondary mb-2">
          Sem campos: o erro que usa este item não leva dados.
        </p>
      ) : (
        <ul className="list-unstyled d-grid gap-2 mb-2">
          {rows.map(({ position, property }) => (
            <PropertyFields
              key={position}
              property={property}
              names={
                new Set([...names].filter((name) => name !== property.name))
              }
              readOnly={readOnly}
              onChange={(changed) => change(position, changed)}
              onRemove={() =>
                onWrite(properties.filter((_, index) => index !== position))
              }
            />
          ))}
        </ul>
      )}
      {readOnly ? null : (
        <CButton color="secondary" variant="outline" size="sm" onClick={add}>
          <CIcon icon={cilPlus} aria-hidden="true" className="me-1" />
          Adicionar campo
        </CButton>
      )}
    </fieldset>
  );
}
