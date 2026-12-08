import {
  cilArrowBottom,
  cilArrowTop,
  cilPencil,
  cilTrash,
} from '@coreui/icons';
import CIcon from '@coreui/icons-react';
import { CButton } from '@coreui/react';

import type { CardFieldDefinition } from '../model/card-field-types';
import { formatName } from './card-field-drafts';

export interface CardTypeFieldRowProps {
  readonly field: CardFieldDefinition;
  readonly first: boolean;
  readonly last: boolean;
  readonly busy: boolean;
  readonly onMove: (offset: -1 | 1) => void;
  readonly onEdit: () => void;
  readonly onRemove: () => void;
}

/** Um campo do tipo na lista: o rótulo, o formato e as ações de subir, descer, editar e remover. */
export function CardTypeFieldRow({
  field,
  first,
  last,
  busy,
  onMove,
  onEdit,
  onRemove,
}: Readonly<CardTypeFieldRowProps>) {
  const details = field.required
    ? `${formatName(field)}, obrigatório`
    : formatName(field);
  return (
    <li className="d-flex flex-wrap align-items-center gap-1">
      <span className="me-auto">
        {field.title}{' '}
        <span className="small text-body-secondary">({details})</span>
      </span>
      <CButton
        type="button"
        variant="ghost"
        size="sm"
        aria-label={`Subir o campo ${field.title}`}
        disabled={busy || first}
        onClick={() => onMove(-1)}
      >
        <CIcon icon={cilArrowTop} aria-hidden="true" />
      </CButton>
      <CButton
        type="button"
        variant="ghost"
        size="sm"
        aria-label={`Descer o campo ${field.title}`}
        disabled={busy || last}
        onClick={() => onMove(1)}
      >
        <CIcon icon={cilArrowBottom} aria-hidden="true" />
      </CButton>
      <CButton
        type="button"
        variant="ghost"
        size="sm"
        aria-label={`Editar o campo ${field.title}`}
        disabled={busy}
        onClick={onEdit}
      >
        <CIcon icon={cilPencil} aria-hidden="true" />
      </CButton>
      <CButton
        type="button"
        color="danger"
        variant="ghost"
        size="sm"
        aria-label={`Remover o campo ${field.title}`}
        disabled={busy}
        onClick={onRemove}
      >
        <CIcon icon={cilTrash} aria-hidden="true" />
      </CButton>
    </li>
  );
}
