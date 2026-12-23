import { cilFilter, cilWarning } from '@coreui/icons';
import CIcon from '@coreui/icons-react';

import { type RuleState, ruleSummary } from '../model/field-visibility';

export interface FieldRuleNoteProps {
  readonly state: RuleState;
}

/** A regra de exibição de um campo em uma linha: a frase dela ou o aviso de que deixou de valer. */
export function FieldRuleNote({ state }: Readonly<FieldRuleNoteProps>) {
  const summary = ruleSummary(state);
  if (summary === undefined) {
    return null;
  }
  const broken = state.kind === 'broken';
  return (
    <span className={broken ? 'd-block text-warning-emphasis' : 'd-block'}>
      <CIcon
        icon={broken ? cilWarning : cilFilter}
        aria-hidden="true"
        className="me-1"
      />
      {broken ? `Regra sem efeito. ${summary}` : summary}
    </span>
  );
}
