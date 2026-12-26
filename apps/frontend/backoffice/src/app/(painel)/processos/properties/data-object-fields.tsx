import { CFormSelect } from '@coreui/react';
import { useId } from 'react';

import { CheckField } from '@/shared/ui/check-field';
import { useDeclarations } from '../declarations-context';
import { FIELD_LABEL } from '../model/conversion';
import { blockIssue } from './block-issue';
import type { FieldProps } from './field-controls';
import { FieldNote } from './field-note';

/** Marca o objeto que representa vários valores, como "pedidos do dia". */
export function CollectionField({ node, update }: Readonly<FieldProps>) {
  const id = useId();
  return (
    <CheckField
      id={id}
      label={FIELD_LABEL.collection}
      className="mb-3"
      checked={node.data.collection === true}
      onChange={(checked) => update({ collection: checked ? true : undefined })}
    />
  );
}

const ITEM_HELP =
  'Liga o objeto a um item das definições do processo, para dizer que campos o dado tem.';

/** O item de dados que o objeto representa; o que já não existe nas definições continua à vista, marcado. */
export function ItemRefField({ node, issues, update }: Readonly<FieldProps>) {
  const id = useId();
  const helpId = useId();
  const { itemDefinitions } = useDeclarations();
  const { itemRef } = node.data;
  const isStray =
    itemRef !== undefined &&
    itemDefinitions.every((item) => item.id !== itemRef);
  const issue = blockIssue({
    issues,
    code: 'unknown-data-item',
    nodeId: node.id,
  });
  return (
    <div className="mb-3">
      <CFormSelect
        id={id}
        label={FIELD_LABEL.itemRef}
        invalid={issue !== undefined}
        aria-describedby={helpId}
        value={itemRef ?? ''}
        onChange={(event) =>
          update({ itemRef: event.target.value || undefined })
        }
      >
        <option value="">Nenhum</option>
        {itemDefinitions.map((item) => (
          <option key={item.id} value={item.id}>
            {item.id}
          </option>
        ))}
        {isStray ? (
          <option value={itemRef}>{`${itemRef} (inválido)`}</option>
        ) : null}
      </CFormSelect>
      <div id={helpId} className="form-text">
        {issue ? <FieldNote help={ITEM_HELP} issue={issue} /> : ITEM_HELP}
      </div>
    </div>
  );
}
