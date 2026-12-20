import type { MigrationBatchItemStatus } from '@/shared/api/migration-contract';

const BATCH_ITEM_STATUS_TEXTS: Readonly<
  Record<MigrationBatchItemStatus, string>
> = {
  PENDING: 'Em fila',
  IN_PROGRESS: 'Em curso',
  DONE: 'Migrada',
  FAILED: 'Falhou',
  CANCELLED: 'Cancelada',
};

export function batchItemStatusText(status: MigrationBatchItemStatus): string {
  return BATCH_ITEM_STATUS_TEXTS[status];
}
