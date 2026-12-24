import { cilPlus } from '@coreui/icons';
import CIcon from '@coreui/icons-react';
import { CButton } from '@coreui/react';
import { useState } from 'react';

import { EmptyState } from '@/shared/ui/states';

import { addItem } from '../model/declaration-edits';
import type { ItemDefinition } from '../model/declarations';
import type { DefinitionsTabProps } from './definitions-types';
import { ItemCard } from './item-card';

interface ItemRow {
  readonly key: string;
  readonly item: ItemDefinition;
}

/** A chave de cada cartão: o id com que o item apareceu, que renomear não troca. */
function useCardKeys(items: readonly ItemDefinition[]) {
  const [renamed, setRenamed] = useState<ReadonlyMap<string, string>>(
    new Map(),
  );
  const taken = new Set<string>();
  const rows: ItemRow[] = [];
  for (const item of items) {
    let key = renamed.get(item.id) ?? item.id;
    while (taken.has(key)) {
      key = `${key}+`;
    }
    taken.add(key);
    rows.push({ key, item });
  }
  const rename = (from: string, to: string) =>
    setRenamed((current) =>
      new Map(current).set(to, current.get(from) ?? from),
    );
  return { rows, rename };
}

/** A aba dos itens de dados do processo, a estrutura do que os erros levam. */
export function ItemsTab(props: Readonly<DefinitionsTabProps>) {
  const { declarations, graph, editor, readOnly } = props;
  const { rows, rename } = useCardKeys(declarations.itemDefinitions);
  const add = () =>
    editor.changeDeclarations({
      update: (current) => addItem({ graph, declarations: current }),
    });
  const addButton = readOnly ? null : (
    <CButton color="primary" size="sm" onClick={add}>
      <CIcon icon={cilPlus} aria-hidden="true" className="me-1" />
      Novo item de dados
    </CButton>
  );
  if (rows.length === 0) {
    return (
      <EmptyState message="Nenhum item de dados definido. Um item de dados dá os campos que um erro leva a quem o captura.">
        {addButton}
      </EmptyState>
    );
  }
  return (
    <>
      {rows.map(({ key, item }) => (
        <ItemCard
          key={key}
          {...props}
          item={item}
          onRename={(to) => rename(item.id, to)}
        />
      ))}
      {addButton}
    </>
  );
}
