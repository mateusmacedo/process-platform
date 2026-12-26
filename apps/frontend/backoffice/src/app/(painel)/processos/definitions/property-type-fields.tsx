import {
  fieldTypes,
  groupFits,
  listItemOfType,
  listItemTypes,
  retypedField,
} from '../model/structure-field-edits';
import {
  countFields,
  innerFieldsOf,
  type ListField,
  type StructureField,
} from '../model/structure-fields';
import { CommittedField } from './committed-field';
import { FieldTypeSelect } from './field-type-select';
import { LAST_LEVEL_NOTE, optionsRefusal } from './structure-texts';

/** A lista de opções escrita uma por linha, sem vazias nem repetidas. */
function optionsOfText(text: string): string[] {
  const options = text
    .split('\n')
    .map((option) => option.trim())
    .filter((option) => option !== '');
  return [...new Set(options)];
}

interface OptionsFieldProps {
  readonly options: readonly string[];
  readonly readOnly: boolean;
  readonly onChange: (options: readonly string[]) => void;
}

function OptionsField({
  options,
  readOnly,
  onChange,
}: Readonly<OptionsFieldProps>) {
  function write(text: string): string | undefined {
    const written = optionsOfText(text);
    const refusal = optionsRefusal(written);
    if (refusal === undefined) {
      onChange(written);
    }
    return refusal;
  }

  return (
    <CommittedField
      label="Opções (uma por linha)"
      rows={3}
      value={options.join('\n')}
      disabled={readOnly}
      onCommit={write}
    />
  );
}

export interface PropertyTypeFieldsProps {
  readonly field: StructureField;
  /** O caminho do campo como a tela o mostra. */
  readonly path: string;
  /** O nível do campo; os da raiz são o primeiro. */
  readonly level: number;
  readonly readOnly: boolean;
  readonly onChange: (field: StructureField) => void;
}

interface ListItemFieldsProps extends PropertyTypeFieldsProps {
  readonly field: ListField;
}

/** O que cada item da lista guarda e, nos itens de opção, as opções deles. */
function ListItemFields({
  field,
  path,
  level,
  readOnly,
  onChange,
}: Readonly<ListItemFieldsProps>) {
  const { item } = field;
  return (
    <>
      <FieldTypeSelect
        label="Cada item da lista"
        value={item.type}
        types={listItemTypes({ level, current: item.type })}
        path={path}
        lostFields={countFields(innerFieldsOf(field))}
        readOnly={readOnly}
        onChange={(type) => onChange({ ...field, item: listItemOfType(type) })}
      />
      {item.type === 'choice' ? (
        <OptionsField
          options={item.options}
          readOnly={readOnly}
          onChange={(options) =>
            onChange({ ...field, item: { ...item, options } })
          }
        />
      ) : null}
    </>
  );
}

/** O tipo do campo e o que só aquele tipo tem: as opções ou o que cada item da lista guarda. */
export function PropertyTypeFields(props: Readonly<PropertyTypeFieldsProps>) {
  const { field, path, level, readOnly, onChange } = props;
  return (
    <>
      <FieldTypeSelect
        label="Tipo"
        value={field.type}
        types={fieldTypes({ level, current: field.type })}
        path={path}
        lostFields={countFields(innerFieldsOf(field))}
        note={groupFits(level) ? undefined : LAST_LEVEL_NOTE}
        readOnly={readOnly}
        onChange={(type) => onChange(retypedField({ field, type }))}
      />
      {field.type === 'list' ? (
        <ListItemFields {...props} field={field} />
      ) : null}
      {field.type === 'choice' ? (
        <OptionsField
          options={field.options}
          readOnly={readOnly}
          onChange={(options) => onChange({ ...field, options })}
        />
      ) : null}
    </>
  );
}
