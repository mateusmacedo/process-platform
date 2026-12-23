import { cilFilter } from '@coreui/icons';
import CIcon from '@coreui/icons-react';
import { CBadge } from '@coreui/react';

import { type RuleState, ruleSummary } from '../model/field-visibility';
import { FieldRuleNote } from '../properties/field-rule-note';

export interface FieldRuleBadgeProps {
  readonly state: RuleState;
}

/** O selo do campo condicional no cartão; a regra que deixou de valer aparece escrita. */
export function FieldRuleBadge({ state }: Readonly<FieldRuleBadgeProps>) {
  if (state.kind === 'always') {
    return null;
  }
  return (
    <span className="d-block">
      <CBadge color="secondary">
        <CIcon icon={cilFilter} aria-hidden="true" className="me-1" />
        Condicional
      </CBadge>
      {state.kind === 'broken' ? (
        <FieldRuleNote state={state} />
      ) : (
        <span className="visually-hidden">{ruleSummary(state)}</span>
      )}
    </span>
  );
}
