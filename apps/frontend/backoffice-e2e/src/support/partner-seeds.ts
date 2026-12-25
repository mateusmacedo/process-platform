import type { PartnerSeed } from './process-service/partners';

/** Uma empresa do espaço, com descrição e valores de extensão, que o painel não mostra nem altera. */
export const STATIONERY_COMPANY: PartnerSeed = {
  partnerId: 'partner-stationery',
  type: 'entity',
  name: 'Papelaria Aurora',
  description: 'Fornecedora de papel',
  extensionElements: { cnpj: '00.000.000/0001-00' },
};

/** Um papel do espaço, sem descrição. */
export const BANK_ROLE: PartnerSeed = {
  partnerId: 'partner-bank',
  type: 'role',
  name: 'Banco',
};
