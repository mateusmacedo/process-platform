import { cilWarning } from '@coreui/icons';
import CIcon from '@coreui/icons-react';

/**
 * Marca do campo que precisa de correção.
 *
 * WHY: o texto fica na cor normal e só o ícone é vermelho, porque a cor `danger-emphasis` do CoreUI quase some no tema
 * escuro.
 */
export function FieldReviewNote() {
  return (
    <span className="d-block text-body">
      <CIcon
        icon={cilWarning}
        size="sm"
        aria-hidden="true"
        className="me-1 text-danger"
      />
      Confira este campo
    </span>
  );
}
