import { useId } from 'react';

import { fieldKeys } from '@/shared/process/field-keys';

import { kindOf } from '../model/block-specs';
import { fieldLabel } from '../model/conversion';
import type { ProcessIssue } from '../model/issues';
import { isRepeated } from '../model/repeated-steps';
import { reviewStepFields } from '../model/step-field-review';
import type { ProcessNode } from '../process-graph';
import type { UpdateStepFieldChange } from '../properties/panel-commands';
import { FieldSettings } from './field-settings';
import { FieldTypePalette } from './field-type-palette';
import { FormFieldList } from './form-field-list';
import type { FormBuilder } from './use-form-builder';
import { useFormDrag } from './use-form-drag';

export interface FormAssemblyProps {
  readonly node: ProcessNode;
  readonly issues: readonly ProcessIssue[];
  readonly builder: FormBuilder;
  readonly readOnly: boolean;
  readonly onChangeField: (change: UpdateStepFieldChange) => void;
  /** Id novo para um subcampo de um grupo. */
  readonly createId: () => string;
}

/** A montagem: os tipos de campo, o formulário e as propriedades do campo selecionado. */
export function FormAssembly({
  node,
  issues,
  builder,
  readOnly,
  onChangeField,
  createId,
}: Readonly<FormAssemblyProps>) {
  const settingsId = useId();
  const drag = useFormDrag({ onInsert: builder.insert, onMove: builder.move });
  const { fields, selectedId } = builder;
  const kind = kindOf(node);
  const nodeId = node.id;
  const reviews = reviewStepFields({ fields, issues, nodeId });
  const selected = reviews.find(({ field }) => field.id === selectedId);
  return (
    <div
      className={
        readOnly
          ? 'form-builder__columns form-builder__columns--read-only'
          : 'form-builder__columns'
      }
    >
      {readOnly ? null : (
        <FieldTypePalette
          kind={kind}
          repeated={isRepeated(node)}
          drag={drag}
          onInsert={builder.insertAfterSelected}
        />
      )}
      <FormFieldList
        title={fieldLabel({ kind, field: 'fields' })}
        reviews={reviews}
        builder={builder}
        drag={drag}
        readOnly={readOnly}
      />
      <section aria-labelledby={settingsId}>
        <h3 id={settingsId} className="h6 fw-semibold">
          Campo selecionado
        </h3>
        {selected === undefined ? (
          <p className="small text-body-secondary mb-0">
            Selecione um campo do formulário para ver as propriedades dele.
          </p>
        ) : (
          <FieldSettings
            key={selected.field.id}
            nodeId={nodeId}
            kind={kind}
            repetition={isRepeated(node) ? node.data.repetition : undefined}
            review={selected}
            currentKey={fieldKeys(fields).get(selected.field.id) ?? ''}
            issues={issues}
            readOnly={readOnly}
            onChange={(patch, merge) =>
              onChangeField({
                nodeId,
                fieldId: selected.field.id,
                patch,
                ...merge,
              })
            }
            createId={createId}
            fields={fields}
            onRuleChange={({ visibleWhen, pinned, discrete }) =>
              onChangeField({
                nodeId,
                fieldId: selected.field.id,
                patch: { visibleWhen },
                pinned,
                discrete,
              })
            }
          />
        )}
      </section>
    </div>
  );
}
