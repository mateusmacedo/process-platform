import {
  innerFieldsOf,
  type ListItem,
  type StructureField,
} from '../model/structure-fields';
import { FIELD_TYPE_LABEL } from './structure-texts';

/** O tipo do campo, ou de cada item da lista, com as opções quando ele as tem. */
function valueText(value: StructureField | ListItem): string {
  const label = FIELD_TYPE_LABEL[value.type];
  return value.type === 'choice'
    ? `${label} (${value.options.join(', ')})`
    : label;
}

function fieldText(field: StructureField): string {
  const title = field.title === '' ? '' : ` (${field.title})`;
  const type =
    field.type === 'list'
      ? `Lista, cada item é ${valueText(field.item)}`
      : valueText(field);
  const required = field.required ? ', obrigatório' : '';
  return `${field.name}${title}: ${type}${required}`;
}

export interface StructureOutlineProps {
  readonly fields: readonly StructureField[];
  /** O nome acessível da lista da raiz; as de dentro ficam sob o campo delas. */
  readonly label?: string;
}

/** A estrutura só para ler, um campo por linha, com os de dentro abaixo do campo que os guarda. */
export function StructureOutline({
  fields,
  label,
}: Readonly<StructureOutlineProps>) {
  return (
    <ul aria-label={label} className="small mb-2">
      {fields.map((field) => {
        const inner = innerFieldsOf(field);
        return (
          <li key={field.name}>
            {fieldText(field)}
            {inner.length === 0 ? null : <StructureOutline fields={inner} />}
          </li>
        );
      })}
    </ul>
  );
}
