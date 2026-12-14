import { createContext, type ReactNode, useContext } from 'react';

import { type ActivityChoices, NO_ACTIVITY_CHOICES } from './activity-choices';

const ActivityChoicesContext =
  createContext<ActivityChoices>(NO_ACTIVITY_CHOICES);

export interface ActivityChoicesProviderProps {
  readonly value: ActivityChoices;
  readonly children: ReactNode;
}

/** Entrega ao painel de propriedades o catálogo de atividades e as conexões do espaço, lidos do serviço. */
export function ActivityChoicesProvider({
  value,
  children,
}: Readonly<ActivityChoicesProviderProps>) {
  return (
    <ActivityChoicesContext.Provider value={value}>
      {children}
    </ActivityChoicesContext.Provider>
  );
}

/** O que o bloco de atividade escolhe; fora de um provedor, nenhuma atividade e nenhuma conexão. */
export function useActivityChoicesContext(): ActivityChoices {
  return useContext(ActivityChoicesContext);
}
