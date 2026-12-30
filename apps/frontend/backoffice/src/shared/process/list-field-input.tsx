import { CFormInput } from '@coreui/react';
import { useId, useRef, useState } from 'react';

import { type FieldInputValue, isTextList } from './fields';
import type { ListItemType } from './item-values';
import { AddItemButton, RemoveItemButton } from './list-item-buttons';

/** O controle de cada item, pelo tipo dele: a data usa o calendário do navegador. */
const ITEM_INPUT_TYPE: Readonly<Record<ListItemType, string>> = {
  text: 'text',
  number: 'number',
  date: 'date',
};

/** As linhas da lista de valores; o que não é lista não tem. */
export function listLines(
  value: FieldInputValue | undefined,
): readonly string[] | undefined {
  return isTextList(value) ? value : undefined;
}

interface ItemRow {
  /** Identidade da linha na tela, que não muda quando outra linha sai. */
  readonly key: string;
  readonly text: string;
}

export interface ListFieldInputProps {
  readonly label: string;
  readonly itemType: ListItemType;
  /** As linhas com que a lista começa, como o processo calculou; sem elas, uma linha em branco. */
  readonly initial?: readonly string[];
  /** Texto de ajuda abaixo da lista, como "Obrigatório.". */
  readonly help?: string;
  /** O nome lido pelo leitor de tela, quando o rótulo visível não basta. */
  readonly accessibleName?: string;
  readonly onChange: (lines: readonly string[]) => void;
}

/**
 * Os itens de um campo de lista de valores, um por linha, no tipo da lista: acrescentar e tirar linhas, até 100. A
 * linha em branco fica enquanto a pessoa preenche e sai no envio, que o formulário confere.
 */
export function ListFieldInput({
  label,
  itemType,
  initial,
  help,
  onChange,
  accessibleName,
}: Readonly<ListFieldInputProps>) {
  const name = accessibleName ?? label;
  const baseId = useId();
  const helpId = `${baseId}-help`;
  const created = useRef(0);
  const newKey = () => {
    created.current += 1;
    return `${baseId}-${created.current}`;
  };
  const [rows, setRows] = useState<readonly ItemRow[]>(() => {
    const lines = initial && initial.length > 0 ? initial : [''];
    return lines.map((text) => ({ key: newKey(), text }));
  });

  function change(next: readonly ItemRow[]) {
    setRows(next);
    onChange(next.map((row) => row.text));
  }

  return (
    <fieldset
      aria-label={accessibleName}
      aria-describedby={help ? helpId : undefined}
    >
      <legend className="form-label fs-6 mb-1">{label}</legend>
      {rows.length === 0 ? (
        <p className="small text-body-secondary mb-1">Nenhum item.</p>
      ) : (
        <ol className="list-unstyled d-grid gap-1 mb-1">
          {rows.map((row, index) => (
            <li key={row.key} className="d-flex gap-1">
              <CFormInput
                size="sm"
                type={ITEM_INPUT_TYPE[itemType]}
                aria-label={`${name}, item ${index + 1}`}
                value={row.text}
                onChange={(event) =>
                  change(
                    rows.map((current) =>
                      current.key === row.key
                        ? { ...current, text: event.target.value }
                        : current,
                    ),
                  )
                }
              />
              <RemoveItemButton
                label={name}
                position={index + 1}
                onRemove={() =>
                  change(rows.filter((current) => current.key !== row.key))
                }
              />
            </li>
          ))}
        </ol>
      )}
      <AddItemButton
        count={rows.length}
        onAdd={() => change([...rows, { key: newKey(), text: '' }])}
      />
      {help ? (
        <div id={helpId} className="form-text">
          {help}
        </div>
      ) : null}
    </fieldset>
  );
}
