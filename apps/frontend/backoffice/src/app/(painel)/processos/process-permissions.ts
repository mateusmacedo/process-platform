import { useOptionalSession } from '@/core/session/session-context';

const CREATE = 'processes:create';
const UPDATE = 'processes:update';
const PUBLISH = 'processes:publish';

/** O que a pessoa pode fazer com os processos do espaço ativo; ler é a barreira da rota, e não entra aqui. */
export interface ProcessPermissions {
  /** Criar e duplicar processo. */
  readonly create: boolean;
  /** Renomear, descrever, arquivar e restaurar. */
  readonly update: boolean;
  /** Publicar e desativar versão. */
  readonly publish: boolean;
}

/** Tudo liberado, como para quem administra a plataforma. */
export const ALL_PROCESS_PERMISSIONS: ProcessPermissions = {
  create: true,
  update: true,
  publish: true,
};

/** As permissões de processo da sessão: as do espaço ativo, ou todas para quem administra a plataforma. */
export function useProcessPermissions(): ProcessPermissions {
  const session = useOptionalSession();
  if (session?.platformAdmin === true) {
    return ALL_PROCESS_PERMISSIONS;
  }
  const granted = session?.permissions;
  return {
    create: granted?.has(CREATE) === true,
    update: granted?.has(UPDATE) === true,
    publish: granted?.has(PUBLISH) === true,
  };
}
