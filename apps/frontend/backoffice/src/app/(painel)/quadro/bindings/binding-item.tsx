import { CButton } from '@coreui/react';
import type { ReactNode } from 'react';

import type { BindingData } from '@/shared/api/binding-contract';

import { occurrenceLines } from './binding-occurrence-text';
import { type BoardNames, bindingText } from './binding-text';

export interface BindingItemProps {
  readonly binding: BindingData;
  readonly names: BoardNames;
  /** O nome do processo no catálogo; sem ele, o processo saiu do catálogo. */
  readonly processName?: string;
  /** Sem ele, o vínculo não pode ser alterado agora. */
  readonly onEdit?: () => void;
  /** Sem ele, o vínculo não pode ser removido agora. */
  readonly onRemove?: () => void;
  /** O que aparece abaixo das frases, como a confirmação da remoção. */
  readonly children?: ReactNode;
}

/** Um vínculo em uso, em frases, com os eventos que não viraram cartão e os botões de alterar e de remover. */
export function BindingItem({
  binding,
  names,
  processName,
  onEdit,
  onRemove,
  children,
}: Readonly<BindingItemProps>) {
  const text = bindingText({ binding, names, processName });
  return (
    <li className="border rounded p-2">
      <div className="d-flex align-items-center gap-2">
        <span className="fw-semibold me-auto">{text.title}</span>
        <span className="badge text-bg-secondary">
          Vínculo na versão {binding.version}
        </span>
        {onEdit ? (
          <CButton
            type="button"
            color="secondary"
            variant="outline"
            size="sm"
            aria-label={`Alterar o vínculo: ${text.title}`}
            onClick={onEdit}
          >
            Alterar
          </CButton>
        ) : null}
        {onRemove ? (
          <CButton
            type="button"
            color="danger"
            variant="outline"
            size="sm"
            aria-label={`Remover o vínculo: ${text.title}`}
            onClick={onRemove}
          >
            Remover
          </CButton>
        ) : null}
      </div>
      {text.lines.map((line) => (
        <p key={line} className="mb-0">
          {line}
        </p>
      ))}
      {occurrenceLines(binding.occurrences).map((line) => (
        <p key={line} className="mb-0 text-warning-emphasis">
          {line}
        </p>
      ))}
      {children}
    </li>
  );
}
