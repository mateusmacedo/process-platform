import { CFormInput } from '@coreui/react';
import { useId } from 'react';

import { FIELD_LABEL } from '../model/conversion';
import { isPassCount, MAX_PASSES, MIN_PASSES } from '../model/fields';
import type { FieldProps } from './field-controls';

const PASSES_HELP =
  'Cada chegada ao Laço conta uma passagem; depois do máximo, o fluxo segue por "Limite atingido".';
const PASSES_PROBLEM = `O máximo de passagens precisa ser um número inteiro de ${MIN_PASSES} a ${MAX_PASSES}.`;

/** O número digitado; vazio ou ilegível, o Laço fica sem máximo, e a validação do processo aponta. */
function passesOf(text: string): number | undefined {
  const trimmed = text.trim();
  if (trimmed === '') {
    return undefined;
  }
  const amount = Number(trimmed);
  return Number.isFinite(amount) ? amount : undefined;
}

/**
 * O máximo de passagens do Laço: um inteiro de 1 a 100. O valor fora disso fica no rascunho como foi digitado, com o
 * aviso no campo, e a publicação o recusa.
 */
export function MaxPassesField({ node, update }: Readonly<FieldProps>) {
  const id = useId();
  const value = node.data.maxPasses;
  const valid = isPassCount(value);
  return (
    <CFormInput
      id={id}
      type="number"
      label={FIELD_LABEL.maxPasses}
      className="mb-3"
      min={MIN_PASSES}
      max={MAX_PASSES}
      step={1}
      required
      text={PASSES_HELP}
      invalid={!valid}
      feedbackInvalid={valid ? undefined : PASSES_PROBLEM}
      value={value === undefined ? '' : String(value)}
      onChange={(event) => update({ maxPasses: passesOf(event.target.value) })}
    />
  );
}
