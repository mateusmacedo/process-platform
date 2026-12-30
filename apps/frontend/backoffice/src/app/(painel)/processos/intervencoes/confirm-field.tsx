import { useEffect, useId, useRef } from 'react';

import { useOptionalSession } from '@/core/session/session-context';
import { sessionAllows } from '@/core/session/session-permissions';
import type { TaskField } from '@/shared/api/task-contract';
import { TaskFieldInput } from '@/shared/process/task-field-input';

import { withoutRowFiles } from './incident-fields';
import { OVERRIDE_PERMISSION, OverrideBlock } from './override-block';
import type { IncidentResolutionForm } from './use-incident-resolution';

interface FormProps {
  readonly form: IncidentResolutionForm;
}

const CHECKED_ON_CONFIRM = 'O valor é conferido na API ao confirmar.';

interface ConfirmFieldProps extends FormProps {
  readonly field: TaskField;
}

/** Um campo da confirmação, com a recusa da conferência abaixo dele; o grupo mostra a das próprias linhas. */
export function ConfirmField({ field, form }: Readonly<ConfirmFieldProps>) {
  const errorId = useId();
  const box = useRef<HTMLDivElement>(null);
  const refusal = form.refused.find((one) => one.name === field.id);
  const isFirst = form.refused[0]?.name === field.id;

  useEffect(() => {
    if (isFirst) {
      box.current
        ?.querySelector<HTMLElement>('input, select, textarea')
        ?.focus();
    }
  }, [isFirst]);

  return (
    <div ref={box}>
      <TaskFieldInput
        field={withoutRowFiles(field)}
        checked={form.checked}
        value={
          Object.hasOwn(form.values, field.id)
            ? form.values[field.id]
            : undefined
        }
        onChange={(value) => form.setValue({ fieldId: field.id, value })}
        errorId={refusal === undefined ? undefined : errorId}
        checkNotice={CHECKED_ON_CONFIRM}
        refused={form.refused}
      />
      {refusal === undefined ? null : (
        <div id={errorId} role="alert" className="invalid-feedback d-block">
          {refusal.message}
        </div>
      )}
      {field.check === undefined ? null : (
        <p className="small text-body-secondary mb-0">{CHECKED_ON_CONFIRM}</p>
      )}
    </div>
  );
}

export function CheckOverrideChoice({ form }: Readonly<FormProps>) {
  const session = useOptionalSession();
  return (
    <OverrideBlock
      allowed={sessionAllows({ session, permission: OVERRIDE_PERMISSION })}
      override={form.override}
      onChange={form.setOverride}
    />
  );
}
