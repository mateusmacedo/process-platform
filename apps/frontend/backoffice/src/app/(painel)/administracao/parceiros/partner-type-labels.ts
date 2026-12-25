import type { PartnerType } from '@/shared/api/partner-contract';

export const PARTNER_TYPE_LABELS: Readonly<Record<PartnerType, string>> = {
  entity: 'Empresa',
  role: 'Papel',
};
