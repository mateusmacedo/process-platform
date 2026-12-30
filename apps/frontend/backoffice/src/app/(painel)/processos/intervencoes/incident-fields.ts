import type { TaskField } from '@/shared/api/task-contract';

function takesValue(field: { readonly type: string }): boolean {
  return field.type !== 'file';
}

/** O grupo sem os subcampos de arquivo, que a confirmação de um incidente não recebe (ADR 0053). */
export function withoutRowFiles(field: TaskField): TaskField {
  if (field.fields === undefined || field.fields.every(takesValue)) {
    return field;
  }
  const withRules = field as TaskField & {
    readonly rowFields?: (row: object) => readonly TaskField[];
  };
  const { rowFields } = withRules;
  return {
    ...withRules,
    fields: field.fields.filter(takesValue),
    ...(rowFields && {
      rowFields: (row: object) => rowFields(row).filter(takesValue),
    }),
  };
}

/** Os campos de arquivo, do topo ou de linha, que a confirmação deixa de fora; o obrigatório a impede. */
export function fileFieldsOf(
  fields: readonly TaskField[],
): readonly TaskField[] {
  return fields.flatMap((field) =>
    [field, ...(field.fields ?? [])].filter((one) => !takesValue(one)),
  );
}
