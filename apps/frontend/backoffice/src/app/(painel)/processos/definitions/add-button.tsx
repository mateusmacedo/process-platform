import { cilPlus } from '@coreui/icons';
import CIcon from '@coreui/icons-react';
import { CButton } from '@coreui/react';

export interface AddButtonProps {
  readonly label: string;
  readonly onClick: () => void;
}

/** O botão que cria um participante ou um fluxo de mensagem na aba da colaboração. */
export function AddButton({ label, onClick }: Readonly<AddButtonProps>) {
  return (
    <CButton color="primary" size="sm" onClick={onClick}>
      <CIcon icon={cilPlus} aria-hidden="true" className="me-1" />
      {label}
    </CButton>
  );
}
