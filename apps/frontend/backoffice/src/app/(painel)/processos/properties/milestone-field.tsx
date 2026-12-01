import { CFormInput } from '@coreui/react';
import { useId } from 'react';

import { FIELD_LABEL } from '../model/conversion';
import type { FieldProps } from './field-controls';

/** Nome do marco do quadro no bloco; vazio, o bloco não tem marco. */
export function MilestoneField({ node, update }: Readonly<FieldProps>) {
  const id = useId();
  const helpId = useId();
  return (
    <div className="mb-3">
      <CFormInput
        id={id}
        label={FIELD_LABEL.milestone}
        aria-describedby={helpId}
        value={node.data.milestone ?? ''}
        onChange={(event) =>
          update({ milestone: event.target.value || undefined })
        }
      />
      <div id={helpId} className="form-text">
        Quando a execução chega a este bloco, o quadro vinculado leva o card
        para a coluna que a configuração dele liga a este nome.
      </div>
    </div>
  );
}
