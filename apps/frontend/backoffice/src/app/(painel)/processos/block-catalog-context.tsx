import { createContext, type ReactNode, useContext } from 'react';

import { type BlockCatalog, LOCAL_BLOCK_CATALOG } from './block-catalog';

const BlockCatalogContext = createContext<BlockCatalog>(LOCAL_BLOCK_CATALOG);

export interface BlockCatalogProviderProps {
  readonly value: BlockCatalog;
  readonly children: ReactNode;
}

/** Entrega à biblioteca, ao seletor de blocos e às propriedades o catálogo de nós lido do serviço. */
export function BlockCatalogProvider({
  value,
  children,
}: Readonly<BlockCatalogProviderProps>) {
  return (
    <BlockCatalogContext.Provider value={value}>
      {children}
    </BlockCatalogContext.Provider>
  );
}

/** Os blocos que o editor oferece; fora de um provedor, os que o painel conhece. */
export function useBlockCatalog(): BlockCatalog {
  return useContext(BlockCatalogContext);
}
