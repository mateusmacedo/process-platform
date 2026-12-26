import { CFormSelect } from '@coreui/react';
import { useId } from 'react';

import { CheckField } from '@/shared/ui/check-field';
import { useDeclarations } from '../declarations-context';
import type { BlockData } from '../model/blocks';
import { FIELD_LABEL } from '../model/conversion';
import { isDataList, representedItem } from '../model/data-lists';
import { blockIssue } from './block-issue';
import type { FieldProps } from './field-controls';
import { FieldNote } from './field-note';

/**
 * Marca o objeto que representa vários valores, como "pedidos do dia". Com um item de dados escolhido, a marca é a dele, e
 * a caixa só a mostra.
 */
export function CollectionField({ node, update }: Readonly<FieldProps>) {
  const id = useId();
  const helpId = useId();
  const params = { data: node.data, declarations: useDeclarations() };
  const item = representedItem(params);
  return (
    <div className="mb-3">
      <CheckField
        id={id}
        label={FIELD_LABEL.collection}
        checked={isDataList(params)}
        disabled={item !== undefined}
        describedBy={item ? helpId : undefined}
        onChange={(checked) =>
          update({ collection: checked ? true : undefined })
        }
      />
      {item ? (
        <div id={helpId} className="form-text">
          {`Quem diz se é uma lista é o item "${item.id}", nas definições do processo.`}
        </div>
      ) : null}
    </div>
  );
}

const ITEM_HELP =
  'Liga o objeto a um item das definições do processo, para dizer que campos o dado tem.';

/** Escolher o item tira a marca de lista do objeto: ela passa a ser a do item, e as duas não podem discordar. */
function itemPatch(itemRef: string): Partial<BlockData> {
  return itemRef === ''
    ? { itemRef: undefined }
    : { itemRef, collection: undefined };
}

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
        onChange={(event) => update(itemPatch(event.target.value))}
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
