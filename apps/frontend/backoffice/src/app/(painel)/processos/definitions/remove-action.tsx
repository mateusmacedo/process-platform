import { cilTrash } from '@coreui/icons';
import CIcon from '@coreui/icons-react';
import { CButton } from '@coreui/react';

export interface RemoveActionProps {
  readonly label: string;
  /** O que o botão remove, com o nome, para leitor de tela. */
  readonly accessibleName: string;
  /** Por que a remoção foi recusada, como o uso por outra definição. */
  readonly refusal: string | null;
  readonly readOnly: boolean;
  readonly onRemove: () => void;
}

/** O botão de remover uma definição e, quando ela não pode sair, o motivo. */
export function RemoveAction({
  label,
  accessibleName,
  refusal,
  readOnly,
  onRemove,
}: Readonly<RemoveActionProps>) {
  return (
    <>
      {refusal === null ? null : (
        <p role="alert" className="small text-danger mb-2">
          {refusal}
        </p>
      )}
      {readOnly ? null : (
        <CButton
          color="danger"
          variant="ghost"
          size="sm"
          aria-label={accessibleName}
          onClick={onRemove}
        >
          <CIcon icon={cilTrash} aria-hidden="true" className="me-1" />
          {label}
        </CButton>
      )}
    </>
  );
}
