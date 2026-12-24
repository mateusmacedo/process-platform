import { CFormTextarea } from '@coreui/react';
import { useId } from 'react';

import type { BaseElement } from '../model/declarations';
import { withDocumentation } from './definitions-types';

export interface DocumentationFieldProps {
  readonly element: BaseElement;
  readonly readOnly: boolean;
  /** Recebe a mudança a aplicar no elemento, que continua o mesmo. */
  readonly onUpdate: (change: <T extends BaseElement>(current: T) => T) => void;
}

/** O texto de documentação de uma definição, o primeiro dos textos que ela guarda. */
export function DocumentationField({
  element,
  readOnly,
  onUpdate,
}: Readonly<DocumentationFieldProps>) {
  const id = useId();
  return (
    <CFormTextarea
      id={id}
      label="Documentação"
      rows={2}
      className="mb-2"
      disabled={readOnly}
      value={element.documentation?.[0]?.text ?? ''}
      onChange={(event) => {
        const text = event.target.value;
        onUpdate((current) => ({
          ...current,
          documentation: withDocumentation({
            documentation: current.documentation,
            text,
          }),
        }));
      }}
    />
  );
}
