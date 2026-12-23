import { cilArrowBottom, cilArrowTop, cilMove, cilTrash } from '@coreui/icons';
import CIcon from '@coreui/icons-react';
import { CButton } from '@coreui/react';
import { useId } from 'react';

import { stepFieldName } from '@/shared/process/field-keys';
import { ruleState } from '../model/field-visibility';
import type { StepFieldReview } from '../model/step-field-review';
import { fieldDetails } from '../model/step-fields';
import { FieldReviewNote } from '../properties/field-review-note';
import { FieldRuleBadge } from './field-rule-badge';
import type { FormBuilder } from './use-form-builder';
import { FORM_FIELD_ROW, type FormDrag } from './use-form-drag';

export interface FormFieldCardProps {
  readonly review: StepFieldReview;
  readonly builder: FormBuilder;
  readonly drag: FormDrag;
  readonly readOnly: boolean;
}

interface CardClassParams {
  readonly selected: boolean;
  readonly index: number;
  readonly count: number;
  readonly slot: number | null;
}

/** O vão de destino aparece na borda do campo de baixo; no fim da lista, na borda de baixo do último. */
function cardClass({ selected, index, count, slot }: CardClassParams): string {
  const names = ['form-builder__field'];
  if (selected) {
    names.push('form-builder__field--selected');
  }
  if (slot === index) {
    names.push('form-builder__field--drop-before');
  }
  if (slot === count && index === count - 1) {
    names.push('form-builder__field--drop-after');
  }
  return names.join(' ');
}

interface FieldActionsProps {
  readonly fieldId: string;
  readonly name: string;
  readonly index: number;
  readonly builder: FormBuilder;
}

function FieldActions({
  fieldId,
  name,
  index,
  builder,
}: Readonly<FieldActionsProps>) {
  return (
    <>
      <CButton
        id={builder.controlId({ fieldId, control: 'up' })}
        variant="ghost"
        size="sm"
        aria-label={`Subir o campo ${name}`}
        disabled={index === 0}
        onClick={() => builder.step({ fieldId, direction: 'up' })}
      >
        <CIcon icon={cilArrowTop} aria-hidden="true" />
      </CButton>
      <CButton
        id={builder.controlId({ fieldId, control: 'down' })}
        variant="ghost"
        size="sm"
        aria-label={`Descer o campo ${name}`}
        disabled={index === builder.fields.length - 1}
        onClick={() => builder.step({ fieldId, direction: 'down' })}
      >
        <CIcon icon={cilArrowBottom} aria-hidden="true" />
      </CButton>
      <CButton
        color="danger"
        variant="ghost"
        size="sm"
        aria-label={`Remover o campo ${name}`}
        onClick={() => builder.remove(fieldId)}
      >
        <CIcon icon={cilTrash} aria-hidden="true" />
      </CButton>
    </>
  );
}

/** Um campo na montagem: selecionar abre as propriedades dele; arrastar e os botões mudam a posição. */
export function FormFieldCard({
  review,
  builder,
  drag,
  readOnly,
}: Readonly<FormFieldCardProps>) {
  const detailsId = useId();
  const { field, position, needsReview } = review;
  const index = position - 1;
  const fieldId = field.id;
  const name = stepFieldName({ field, position });
  const selected = builder.selectedId === fieldId;
  const rowMark = { [FORM_FIELD_ROW]: index };
  return (
    <li
      {...rowMark}
      className={cardClass({
        selected,
        index,
        count: builder.fields.length,
        slot: drag.slot,
      })}
      draggable={!readOnly}
      onDragStart={(event) =>
        drag.start({
          event,
          source: { kind: 'field', fieldId, fromIndex: index },
        })
      }
      onDragEnd={drag.end}
    >
      {readOnly ? null : (
        <CIcon
          icon={cilMove}
          className="flex-shrink-0 text-body-secondary"
          aria-hidden="true"
        />
      )}
      <button
        type="button"
        id={builder.controlId({ fieldId, control: 'select' })}
        className="form-builder__select"
        aria-label={`Selecionar o campo ${name}`}
        aria-describedby={detailsId}
        aria-current={selected}
        onClick={() => builder.select(fieldId)}
      >
        <span className="d-block fw-semibold text-truncate">{name}</span>
        <span id={detailsId} className="d-block small text-body-secondary">
          {fieldDetails(field)}
          {needsReview ? <FieldReviewNote /> : null}
          <FieldRuleBadge
            state={ruleState({ fields: builder.fields, fieldId })}
          />
        </span>
      </button>
      {readOnly ? null : (
        <FieldActions
          fieldId={fieldId}
          name={name}
          index={index}
          builder={builder}
        />
      )}
    </li>
  );
}
