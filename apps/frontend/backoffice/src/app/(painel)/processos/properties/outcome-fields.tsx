import { CFormFeedback, CFormInput } from '@coreui/react';
import { useId } from 'react';

import { useDeclarations } from '../declarations-context';
import type { BlockData, EndOutcome } from '../model/blocks';
import { FIELD_LABEL } from '../model/conversion';
import { definitionsOf } from '../model/declarations';
import { OUTCOMES } from '../model/fields';
import { Choice, type FieldProps } from './field-controls';

const LAST_END_DECIDES =
  'Quando mais de um caminho chega a um Fim, vale o desfecho do último que chegar.';

const TERMINATION_DECIDES =
  'Este Fim encerra tudo: o desfecho dele vale na hora, mesmo com outros caminhos abertos.';

/** Escolher "Outro" abre o nome do desfecho; escolher da lista apaga um nome antigo. */
export function outcomePatch(outcome: EndOutcome): Partial<BlockData> {
  return outcome === 'other'
    ? { outcome, outcomeLabel: '' }
    : { outcome, outcomeLabel: undefined };
}

/** O desfecho do Fim, com a regra de qual deles vale quando há mais de um. */
export function OutcomeField({ node, update }: Readonly<FieldProps>) {
  const declarations = useDeclarations();
  const terminates = definitionsOf(node.data, declarations).some(
    ({ type }) => type === 'terminate',
  );
  return (
    <>
      <Choice
        label={FIELD_LABEL.outcome}
        value={node.data.outcome}
        options={OUTCOMES}
        placeholder="Escolha o desfecho"
        onChange={(outcome) => update(outcomePatch(outcome))}
      />
      <p className="form-text mb-3">
        {terminates ? TERMINATION_DECIDES : LAST_END_DECIDES}
      </p>
    </>
  );
}

export function OutcomeLabelField({ node, update }: Readonly<FieldProps>) {
  const id = useId();
  const feedbackId = useId();
  if (node.data.outcome !== 'other') {
    return null;
  }
  const blank = (node.data.outcomeLabel ?? '').trim() === '';
  return (
    <div className="mb-3">
      <CFormInput
        id={id}
        label={FIELD_LABEL.outcomeLabel}
        required
        invalid={blank}
        aria-describedby={blank ? feedbackId : undefined}
        value={node.data.outcomeLabel ?? ''}
        onChange={(event) => update({ outcomeLabel: event.target.value })}
      />
      {blank ? (
        <CFormFeedback invalid id={feedbackId} className="d-block">
          Dê um nome ao desfecho.
        </CFormFeedback>
      ) : null}
    </div>
  );
}
