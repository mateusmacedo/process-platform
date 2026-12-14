import type { ConnectionSeed } from './process-service/connections';

/** O segredo da conexão HTTP de exemplo: o teste confere que ele chega ao cofre e nunca volta à tela. */
export const ERP_SECRET = 'Bearer s3gr3d0-do-erp';

/** Uma conexão HTTP do espaço, com o cabeçalho de idempotência e o segredo no `Authorization`. */
export const ERP_CONNECTION: ConnectionSeed = {
  connectionId: 'connection-erp',
  name: 'ERP',
  type: 'http',
  destination: 'https://erp.exemplo.com',
  capacity: 3,
  idempotencyHeader: 'Idempotency-Key',
  authHeader: 'Authorization',
  secret: ERP_SECRET,
};

/** Uma conexão de e-mail do espaço, com o endereço que recebe as respostas (o remetente é o da plataforma). */
export const NOTICES_CONNECTION: ConnectionSeed = {
  connectionId: 'connection-notices',
  name: 'Avisos',
  type: 'email',
  destination: 'avisos@exemplo.com',
};
