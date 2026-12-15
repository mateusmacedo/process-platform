import type { RealtimeStatus } from '@/shared/api/realtime-channel';

const NOTES: Partial<Record<RealtimeStatus, string>> = {
  reconnecting: 'Reconectando…',
};

export interface RealtimeNoteProps {
  readonly status: RealtimeStatus;
}

/** Aviso discreto de que a tela deixou de acompanhar as mudanças; some quando a conexão está de pé. */
export function RealtimeNote({ status }: Readonly<RealtimeNoteProps>) {
  const text = NOTES[status];
  if (text === undefined) {
    return null;
  }
  return <output className="d-block small text-body-secondary">{text}</output>;
}
