import { cilLibrary } from '@coreui/icons';
import CIcon from '@coreui/icons-react';
import { CBadge, CButton } from '@coreui/react';

import { isDeclarationIssue, type ProcessIssue } from '../model/issues';

export interface DefinitionsButtonProps {
  /** Os problemas do processo principal; só os das definições contam no aviso. */
  readonly issues: readonly ProcessIssue[];
  readonly onOpen: () => void;
}

/** Abre as definições do processo, avisando quantos problemas há nelas. */
export function DefinitionsButton({
  issues,
  onOpen,
}: Readonly<DefinitionsButtonProps>) {
  const count = issues.filter(isDeclarationIssue).length;
  return (
    <CButton
      color="secondary"
      variant="outline"
      size="sm"
      className="w-100 mb-3 d-flex align-items-center justify-content-center gap-2"
      onClick={onOpen}
    >
      <CIcon icon={cilLibrary} aria-hidden="true" />
      Definições
      {count > 0 ? (
        <CBadge color="danger">
          {count}
          <span className="visually-hidden">
            {count === 1 ? ' problema' : ' problemas'}
          </span>
        </CBadge>
      ) : null}
    </CButton>
  );
}
