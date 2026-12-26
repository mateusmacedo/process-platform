import { cilPencil } from '@coreui/icons';
import CIcon from '@coreui/icons-react';
import { CButton } from '@coreui/react';

import { stepFieldName } from '@/shared/process/field-keys';

import { kindOf } from '../model/block-specs';
import { fieldLabel } from '../model/conversion';
import { ruleState } from '../model/field-visibility';
import type { ProcessIssue } from '../model/issues';
import { returnsResults } from '../model/script-blocks';
import { reviewStepFields } from '../model/step-field-review';
import { fieldDetails } from '../model/step-fields';
import type { ProcessNode } from '../process-graph';
import { FieldReviewNote } from './field-review-note';
import { FieldRuleNote } from './field-rule-note';

export interface StepFieldsSummaryProps {
  readonly node: ProcessNode;
  /** Problemas do bloco, para marcar os campos que precisam de correção. */
  readonly issues: readonly ProcessIssue[];
  readonly onOpen: () => void;
}

const NO_FIELDS = 'Nenhum campo: a etapa é resolvida sem preencher nada.';
const NO_RESULTS =
  'Nenhum resultado: declare ao menos um para o script devolver.';

/**
 * Resumo dos campos que a pessoa preenche ao resolver a etapa, ou dos resultados que o script devolve, com a entrada
 * para o construtor, onde eles mudam.
 */
export function StepFieldsSummary({
  node,
  issues,
  onOpen,
}: Readonly<StepFieldsSummaryProps>) {
  const fields = node.data.fields ?? [];
  const reviews = reviewStepFields({
    fields,
    issues,
    nodeId: node.id,
  });
  const kind = kindOf(node);
  const legend = fieldLabel({ kind, field: 'fields' });
  return (
    <fieldset className="mb-3">
      <legend className="fs-6 fw-semibold">{legend}</legend>
      {reviews.length === 0 ? (
        <p className="small text-body-secondary mb-2">
          {returnsResults(kind) ? NO_RESULTS : NO_FIELDS}
        </p>
      ) : (
        <ol className="list-unstyled d-grid gap-1 mb-2 small">
          {reviews.map(({ field, position, needsReview }) => (
            <li key={field.id}>
              <span className="fw-semibold">
                {stepFieldName({ field, position })}
              </span>
              <span className="text-body-secondary">
                {` (${fieldDetails(field)})`}
              </span>
              {needsReview ? <FieldReviewNote /> : null}
              {field.type === 'group' ? (
                <ul className="text-body-secondary mb-0">
                  {(field.fields ?? []).map((subfield, index) => (
                    <li key={subfield.id}>
                      {stepFieldName({
                        field: subfield,
                        position: index + 1,
                      })}
                      {` (${fieldDetails(subfield)})`}
                    </li>
                  ))}
                </ul>
              ) : null}
              <span className="d-block text-body-secondary">
                <FieldRuleNote
                  state={ruleState({ fields, fieldId: field.id })}
                />
              </span>
            </li>
          ))}
        </ol>
      )}
      <CButton color="secondary" variant="outline" size="sm" onClick={onOpen}>
        <CIcon icon={cilPencil} aria-hidden="true" className="me-1" />
        Abrir o construtor
      </CButton>
    </fieldset>
  );
}
