import { CButton } from '@coreui/react';
import { useId, useState } from 'react';
import { NOT_CHECKED_HERE } from '@/shared/process/field-check';
import type { FieldValues, StepField } from '@/shared/process/fields';
import { NotCheckedNotice } from '@/shared/process/not-checked-notice';
import { TaskFieldInput } from '@/shared/process/task-field-input';
import {
  type FormRulesStatus,
  useFormRules,
} from '@/shared/process/use-form-rules';

import type { BlockKind } from '../model/blocks';
import { previewFields } from './preview-fields';

export interface FormPreviewProps {
  readonly kind: BlockKind;
  /** A etapa abre uma tarefa por instância. */
  readonly repeated?: boolean;
  readonly fields: readonly StepField[];
}

interface FormRulesNoticeProps {
  readonly status: FormRulesStatus;
  readonly onRetry: () => void;
}

/** O que dizer enquanto as regras de exibição não podem ser calculadas. */
function FormRulesNotice({ status, onRetry }: Readonly<FormRulesNoticeProps>) {
  if (status === 'ready') {
    return null;
  }
  if (status === 'loading') {
    return (
      <output className="small text-body-secondary">
        Carregando os campos condicionais...
      </output>
    );
  }
  return (
    <div className="alert alert-danger small py-2 mb-0" role="alert">
      Não foi possível mostrar os campos condicionais.
      <CButton
        type="button"
        color="link"
        size="sm"
        className="py-0"
        onClick={onRetry}
      >
        Tentar de novo
      </CButton>
    </div>
  );
}

/** O formulário com os mesmos controles da tarefa. O que se preenche aqui fica só na tela. */
export function FormPreview({
  kind,
  repeated,
  fields,
}: Readonly<FormPreviewProps>) {
  const headingId = useId();
  const [values, setValues] = useState<FieldValues>({});
  const preview = previewFields({ fields, kind, repeated });
  const { shown, omitted, calculated } = preview;
  const rules = useFormRules(shown);
  const visible = rules.visible(values);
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
      <FormRulesNotice status={rules.status} onRetry={rules.retry} />
      {shown.length === 0 ? (
        <p className="mb-0">Nenhum campo para mostrar.</p>
      ) : (
        <div className="d-grid gap-2">
          {visible.map((field) => (
            <div key={field.id}>
              <TaskFieldInput
                field={field}
                value={
                  Object.hasOwn(values, field.id) ? values[field.id] : undefined
                }
                onChange={(value) =>
                  setValues((current) => ({ ...current, [field.id]: value }))
                }
                checkNotice={NOT_CHECKED_HERE}
              />
              <NotCheckedNotice field={field} />
            </div>
          ))}
        </div>
      )}
    </section>
  );
}
