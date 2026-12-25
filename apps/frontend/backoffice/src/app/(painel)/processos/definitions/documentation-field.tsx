import { CFormTextarea } from '@coreui/react';
import { useId } from 'react';

import type { DocumentationEntry } from '../model/declarations';
import { withDocumentation } from './definitions-types';

/** O que a documentação precisa do elemento; a expressão de correlação pode não ter id. */
interface Documented {
  readonly documentation?: readonly DocumentationEntry[];
}

export interface DocumentationFieldProps {
  readonly element: Documented;
  /** O rótulo, quando o cartão tem mais de uma documentação. */
  readonly label?: string;
  readonly readOnly: boolean;
  /** Recebe a mudança a aplicar no elemento, que continua o mesmo. */
  readonly onUpdate: (change: <T extends Documented>(current: T) => T) => void;
}

/** O texto de documentação de uma definição, o primeiro dos textos que ela guarda. */
export function DocumentationField({
  element,
  label = 'Documentação',
  readOnly,
  onUpdate,
}: Readonly<DocumentationFieldProps>) {
  const id = useId();
  return (
    <CFormTextarea
      id={id}
      label={label}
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
