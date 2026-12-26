import { cilPlus, cilTrash } from '@coreui/icons';
import CIcon from '@coreui/icons-react';
import { CButton } from '@coreui/react';

import { MAX_LIST_ITEMS } from './item-values';

export interface AddItemButtonProps {
  /** Quantos itens a lista já tem; no máximo, o botão trava e a tela diz por quê. */
  readonly count: number;
  readonly onAdd: () => void;
}

export function AddItemButton({ count, onAdd }: Readonly<AddItemButtonProps>) {
  const full = count >= MAX_LIST_ITEMS;
  return (
    <>
      <CButton
        color="secondary"
        variant="outline"
        size="sm"
        disabled={full}
        onClick={onAdd}
      >
        <CIcon icon={cilPlus} aria-hidden="true" className="me-1" />
        Acrescentar item
      </CButton>
      {full ? (
        <p className="form-text mb-0">
          A lista chegou a {MAX_LIST_ITEMS} itens, o máximo.
        </p>
      ) : null}
    </>
  );
}

export interface RemoveItemButtonProps {
  /** O nome da lista. */
  readonly label: string;
  /** O lugar do item na lista, a partir de 1. */
  readonly position: number;
  readonly onRemove: () => void;
}

export function RemoveItemButton({
  label,
  position,
  onRemove,
}: Readonly<RemoveItemButtonProps>) {
  return (
    <CButton
      color="danger"
      variant="ghost"
      size="sm"
      aria-label={`Tirar o item ${position} de ${label}`}
      onClick={onRemove}
    >
      <CIcon icon={cilTrash} aria-hidden="true" />
    </CButton>
  );
}
