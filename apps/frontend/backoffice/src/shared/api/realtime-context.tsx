'use client';

import { createContext, type ReactNode, useContext } from 'react';

import type { RealtimeChannel } from './realtime-channel';
import { createEventSourceChannel } from './realtime-event-source';

const RealtimeContext = createContext<RealtimeChannel>(
  createEventSourceChannel(),
);

export interface RealtimeProviderProps {
  /** O canal que as telas de dentro passam a usar. */
  readonly value: RealtimeChannel;
  readonly children: ReactNode;
}

/** Troca o canal de tempo real das telas de dentro; é por aqui que um teste entrega o `EventSource` falso. */
export function RealtimeProvider({
  value,
  children,
}: Readonly<RealtimeProviderProps>) {
  return <RealtimeContext value={value}>{children}</RealtimeContext>;
}

/** O canal de tempo real: o do `EventSource` ou o que um `RealtimeProvider` entregou. */
export function useRealtimeChannel(): RealtimeChannel {
  return useContext(RealtimeContext);
}
