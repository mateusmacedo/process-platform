import { CFormInput } from '@coreui/react';
import { useId } from 'react';

import { isDataKey } from '@/shared/process/data-keys';
import { STEPS_ROOT } from '@/shared/process/expression';
import { CheckField } from '@/shared/ui/check-field';

import { FIELD_LABEL } from '../model/conversion';
import { stepKeys } from '../model/data-catalog';
import type { FieldProps } from './field-controls';

export const KEY_FORMAT_HELP =
  'Use letras minúsculas, números e "_", começando por letra.';

/** Chave do bloco nas expressões: a escrita ou, com o campo vazio, a sugerida pelo título. */
export function KeyField({ node, graph, update }: Readonly<FieldProps>) {
  const id = useId();
  const helpId = useId();
  const written = node.data.key ?? '';
  const current = stepKeys(graph).get(node.id) ?? '';
  const invalid = written.trim() !== '' && !isDataKey(written.trim());
  return (
    <div className="mb-3">
      <CFormInput
        id={id}
        label={FIELD_LABEL.key}
        placeholder={current}
        invalid={invalid}
        aria-describedby={helpId}
        value={written}
        onChange={(event) => update({ key: event.target.value || undefined })}
      />
      <div id={helpId} className="form-text">
        {invalid ? (
          KEY_FORMAT_HELP
        ) : (
          <>
            Os blocos seguintes leem os dados deste como{' '}
            <code>
              {STEPS_ROOT}.{current}
            </code>
            .
          </>
        )}
      </div>
    </div>
  );
}

/** Liga a decisão automática: com ela, as condições dos ramos são calculadas com os dados dos blocos anteriores. */
export function AutomaticField({ node, update }: Readonly<FieldProps>) {
  const id = useId();
  const helpId = useId();
  return (
    <div className="mb-3">
      <CheckField
        id={id}
        label={FIELD_LABEL.automatic}
        describedBy={helpId}
        checked={node.data.automatic === true}
        onChange={(checked) =>
          update({ automatic: checked ? true : undefined })
        }
      />
      <div id={helpId} className="form-text">
        Marcada, o processo segue pelo ramo cuja condição for atendida, sem
        esperar ninguém. Desmarcada, uma pessoa escolhe o caminho.
      </div>
    </div>
  );
}
