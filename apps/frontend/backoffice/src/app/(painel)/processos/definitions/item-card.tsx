import { cilTrash } from '@coreui/icons';
import CIcon from '@coreui/icons-react';
import { CButton, CFormSelect } from '@coreui/react';
import { useId, useState } from 'react';

import { CheckField } from '@/shared/ui/check-field';

import {
  changeItem,
  declarationIds,
  itemUsage,
  removeItem,
  renameItem,
} from '../model/declaration-edits';
import type { ItemDefinition } from '../model/declarations';
import { declarationIssues } from '../model/issues';
import {
  type StructureField,
  structureFieldsOf,
  withStructureFields,
} from '../model/structure-fields';
import { placeIssues } from '../model/structure-issues';
import { IssueList } from '../properties/issue-list';
import { CommittedField } from './committed-field';
import { type DefinitionsTabProps, inUseMessage } from './definitions-types';
import { DocumentationField } from './documentation-field';
import { withImportedStructure } from './imported-structure';
import { ItemStructureFields } from './item-structure-fields';
import { StructureImport } from './structure-import';

/** Identificador que o `process` aceita como id e que não confunde o problema de um campo (`<id>.<campo>`). */
const ITEM_ID = /^[A-Za-z_][A-Za-z0-9_-]{0,39}$/;

interface ItemEditsParams extends DefinitionsTabProps {
  readonly item: ItemDefinition;
  readonly onRename: (to: string) => void;
}

/** As mudanças de um item: o que o cartão grava nas definições. */
function useItemEdits(params: ItemEditsParams) {
  const { item, declarations, graph, editor, onRename } = params;
  const [refusal, setRefusal] = useState<string | null>(null);

  function update(
    change: (current: ItemDefinition) => ItemDefinition,
    typing?: string,
  ) {
    editor.changeDeclarations({
      key: typing === undefined ? undefined : `item:${item.id}:${typing}`,
      update: (current) =>
        changeItem({ declarations: current, id: item.id, change }),
    });
  }

  function rename(value: string): string | undefined {
    const next = value.trim();
    if (!ITEM_ID.test(next)) {
      return 'Use letras, números, "_" e "-", começando por letra ou "_".';
    }
    if (declarationIds({ graph, declarations }).has(next)) {
      return 'Outra definição já usa esse identificador.';
    }
    onRename(next);
    const renamedItem = { from: item.id, to: next };
    editor.changeDeclarations({
      update: (current) =>
        renameItem({ declarations: current, ...renamedItem }),
      renamedItem,
    });
    return undefined;
  }

  function writeFields(fields: readonly StructureField[], typing?: string) {
    update((current) => withStructureFields({ item: current, fields }), typing);
  }

  function remove() {
    const usage = itemUsage({ graph, declarations, itemId: item.id });
    if (usage.length > 0) {
      setRefusal(inUseMessage(usage));
      return;
    }
    editor.changeDeclarations({
      update: (current) => removeItem({ declarations: current, id: item.id }),
    });
  }

  return { refusal, update, rename, writeFields, remove };
}

interface ItemAttributesProps {
  readonly item: ItemDefinition;
  readonly readOnly: boolean;
  readonly onRename: (id: string) => string | undefined;
  readonly onUpdate: (
    change: (current: ItemDefinition) => ItemDefinition,
    typing?: string,
  ) => void;
}

/** Identificador, natureza, se é coleção e documentação do item. */
function ItemAttributes({
  item,
  readOnly,
  onRename,
  onUpdate,
}: Readonly<ItemAttributesProps>) {
  const kindId = useId();
  const collectionId = useId();
  return (
    <>
      <CommittedField
        label="Identificador"
        value={item.id}
        disabled={readOnly}
        onCommit={onRename}
      />
      <CFormSelect
        id={kindId}
        label="Natureza"
        size="sm"
        className="mb-2"
        disabled={readOnly}
        value={item.kind ?? 'information'}
        onChange={(event) => {
          const kind =
            event.target.value === 'physical' ? 'physical' : 'information';
          onUpdate((current) => ({ ...current, kind }));
        }}
      >
        <option value="information">Informação</option>
        <option value="physical">Físico</option>
      </CFormSelect>
      <CheckField
        id={collectionId}
        className="mb-2"
        label="É uma coleção (vários valores)"
        disabled={readOnly}
        checked={item.collection === true}
        onChange={(collection) =>
          onUpdate((current) => ({ ...current, collection }))
        }
      />
      <DocumentationField
        element={item}
        readOnly={readOnly}
        onUpdate={(change) => onUpdate(change, 'documentation')}
      />
    </>
  );
}

export interface ItemCardProps extends DefinitionsTabProps {
  readonly item: ItemDefinition;
  /** Avisa o id novo antes de o item mudar, para o cartão continuar o mesmo. */
  readonly onRename: (to: string) => void;
}

/** Um item de dados: identificador, natureza, se é coleção, documentação e a estrutura que os erros levam. */
export function ItemCard(props: Readonly<ItemCardProps>) {
  const { item, issues, readOnly } = props;
  const headingId = useId();
  const { refusal, update, rename, writeFields, remove } = useItemEdits(props);
  const fields = structureFieldsOf(item);
  const placed = placeIssues({
    issues: declarationIssues(issues, item.id),
    itemId: item.id,
    fields,
  });
  return (
    <section aria-labelledby={headingId} className="border rounded p-3 mb-3">
      <h3 id={headingId} className="h6">{`Item de dados ${item.id}`}</h3>
      <ItemAttributes
        item={item}
        readOnly={readOnly}
        onRename={rename}
        onUpdate={update}
      />
      <ItemStructureFields
        fields={fields}
        issues={placed.byPath}
        readOnly={readOnly}
        onWrite={writeFields}
      />
      {readOnly ? null : (
        <StructureImport
          place={`em ${item.id}`}
          replaces={item.structure !== undefined}
          documented={(item.documentation?.[0]?.text ?? '') !== ''}
          onUse={(imported) =>
            update((current) =>
              withImportedStructure({ item: current, imported }),
            )
          }
        />
      )}
      <IssueList issues={placed.ofItem} />
      {refusal === null ? null : (
        <p role="alert" className="small text-danger mb-2">
          {refusal}
        </p>
      )}
      {readOnly ? null : (
        <CButton
          color="danger"
          variant="ghost"
          size="sm"
          aria-label={`Remover o item ${item.id}`}
          onClick={remove}
        >
          <CIcon icon={cilTrash} aria-hidden="true" className="me-1" />
          Remover item
        </CButton>
      )}
    </section>
  );
}
