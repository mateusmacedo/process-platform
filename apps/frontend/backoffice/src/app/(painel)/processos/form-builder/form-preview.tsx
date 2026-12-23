import { useId, useState } from 'react';

import type { FieldValues, StepField } from '@/shared/process/fields';
import { TaskFieldInput } from '@/shared/process/task-field-input';

import type { BlockKind } from '../model/blocks';
import { previewFields } from './preview-fields';

export interface FormPreviewProps {
  readonly kind: BlockKind;
  readonly fields: readonly StepField[];
}

/** O formulário com os mesmos controles da tarefa. O que se preenche aqui fica só na tela. */
export function FormPreview({ kind, fields }: Readonly<FormPreviewProps>) {
  const headingId = useId();
  const [values, setValues] = useState<FieldValues>({});
  const { shown, omitted, calculated } = previewFields({ fields, kind });
  return (
    <section
      className="form-builder__preview d-grid gap-3"
      aria-labelledby={headingId}
    >
      <div>
        <h3 id={headingId} className="h6 fw-semibold">
          Prévia do formulário
        </h3>
        <p className="small text-body-secondary mb-0">
          É assim que a pessoa vê os campos ao resolver a etapa. O que você
          preencher aqui não é gravado.
        </p>
      </div>
      {omitted.length > 0 ? (
        <div className="alert alert-warning small py-2 mb-0">
          {`Fora da tarefa, confira: ${omitted.join(', ')}.`}
        </div>
      ) : null}
      {calculated.length > 0 ? (
        <p className="small text-body-secondary mb-0">
          {`Com valor calculado na tarefa: ${calculated.join(', ')}.`}
        </p>
      ) : null}
      {shown.length === 0 ? (
        <p className="mb-0">Nenhum campo para mostrar.</p>
      ) : (
        <div className="d-grid gap-2">
          {shown.map((field) => (
            <TaskFieldInput
              key={field.id}
              field={field}
              value={
                Object.hasOwn(values, field.id) ? values[field.id] : undefined
              }
              onChange={(value) =>
                setValues((current) => ({ ...current, [field.id]: value }))
              }
            />
          ))}
        </div>
      )}
    </section>
  );
}
