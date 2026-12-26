import { fireEvent, render, screen, within } from '@testing-library/react';
import { useState } from 'react';

import type { ProcessApi } from '@/shared/api/process-api';
import { fakeProcessApi } from '@/shared/api/process-api-fake';
import { ProcessProviders } from '@/shared/process/process-providers-test-kit';

import type { DeclarationChange } from '../declaration-commands';
import {
  type Declarations,
  EMPTY_DECLARATIONS,
  type ItemDefinition,
} from '../model/declarations';
import type { ProcessIssue } from '../model/issues';
import { ItemsTab } from './items-tab';

export interface ItemsScreenParams {
  readonly items: readonly ItemDefinition[];
  readonly issues?: readonly ProcessIssue[];
  readonly readOnly?: boolean;
  readonly processes?: ProcessApi;
  /** O workspace ativo; com `null`, sem nenhum. */
  readonly workspaceId?: string | null;
}

/** O que a aba gravou até agora. */
export interface ItemsSeen {
  declarations: Declarations;
  /** A chave de cada mudança, na ordem; a ausente é um passo só do desfazer. */
  readonly keys: (string | undefined)[];
}

interface ItemsHarnessProps extends ItemsScreenParams {
  readonly seen: ItemsSeen;
}

function ItemsHarness({
  issues = [],
  readOnly = false,
  seen,
}: Readonly<ItemsHarnessProps>) {
  const [declarations, setDeclarations] = useState(seen.declarations);
  seen.declarations = declarations;
  return (
    <ItemsTab
      declarations={declarations}
      graph={{ nodes: [], edges: [] }}
      issues={issues}
      readOnly={readOnly}
      editor={{
        changeDeclarations: ({ update, key }: DeclarationChange) => {
          seen.keys.push(key);
          setDeclarations(update);
        },
        pinDataKeys: () => undefined,
        createId: () => 'novo',
        canUndo: false,
        canRedo: false,
        undo: () => undefined,
        redo: () => undefined,
      }}
    />
  );
}

/** A aba dos itens de dados com os itens dados, como a janela das definições a mostra. */
export function openItems(params: ItemsScreenParams): ItemsSeen {
  const { items, processes = fakeProcessApi(), workspaceId } = params;
  const seen: ItemsSeen = {
    declarations: { ...EMPTY_DECLARATIONS, itemDefinitions: items },
    keys: [],
  };
  render(
    <ProcessProviders processes={processes} workspaceId={workspaceId}>
      <ItemsHarness {...params} seen={seen} />
    </ProcessProviders>,
  );
  return seen;
}

/** As propriedades que o documento do primeiro item tem agora. */
export function propertiesSeen(seen: ItemsSeen) {
  return seen.declarations.itemDefinitions[0]?.structure?.properties;
}

/** O campo pelo caminho dele, como `itens[].preco`. */
export function fieldAt(path: string): HTMLElement {
  return screen.getByRole('listitem', { name: `Campo ${path}` });
}

/** O controle do próprio campo, que vem antes dos controles dos campos de dentro. */
export function controlOf(path: string, label: string): HTMLElement {
  return within(fieldAt(path)).getAllByLabelText(label)[0];
}

export function pick(control: HTMLElement, value: string): void {
  fireEvent.change(control, { target: { value } });
}

/** Escreve num campo que só grava ao sair dele. */
export function commit(control: HTMLElement, value: string): void {
  pick(control, value);
  fireEvent.blur(control);
}

export function press(name: string): void {
  fireEvent.click(screen.getByRole('button', { name }));
}
