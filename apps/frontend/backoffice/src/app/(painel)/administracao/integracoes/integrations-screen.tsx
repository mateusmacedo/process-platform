'use client';

import { CTab, CTabContent, CTabList, CTabPanel, CTabs } from '@coreui/react';
import { useState } from 'react';
import { InboundTab } from './inbound-tab';
import { WebhooksTab } from './webhooks-tab';

const WEBHOOKS_TAB = 'webhooks';
const INBOUND_TAB = 'inbound';

/**
 * "Integrações": as inscrições de saída (webhooks) e as integrações de entrada do workspace ativo. A aba ativa monta a
 * própria lista; a outra não faz leitura até a pessoa abri-la.
 */
export function IntegrationsScreen() {
  const [tab, setTab] = useState<string>(WEBHOOKS_TAB);
  return (
    <CTabs activeItemKey={tab} onChange={(key) => setTab(String(key))}>
      <CTabList variant="underline">
        <CTab itemKey={WEBHOOKS_TAB}>Webhooks</CTab>
        <CTab itemKey={INBOUND_TAB}>Entradas</CTab>
      </CTabList>
      <CTabContent>
        <CTabPanel className="pt-3" itemKey={WEBHOOKS_TAB}>
          {tab === WEBHOOKS_TAB && <WebhooksTab />}
        </CTabPanel>
        <CTabPanel className="pt-3" itemKey={INBOUND_TAB}>
          {tab === INBOUND_TAB && <InboundTab />}
        </CTabPanel>
      </CTabContent>
    </CTabs>
  );
}
