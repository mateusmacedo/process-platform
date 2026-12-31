# Pacote 2, desenho e `process`: política de agente na etapa (#287, passos 2.2 e 2.3)

Leia `construcao-comum.md` (as restrições valem iguais), `contrato-politica-e-posse.md`, `contrato-agentes.md`, o ADR 0067, a issue #287 e a seção 3 de `retornos/posse.md`.

**Seus arquivos**: `packages/process-graph/**`, `packages/process-document/**`, `apps/backend/process/**` (menos `scripts/`), e a permissão do `process` no Terraform local, se faltar.

1. **`process-graph`**: `AgentPolicy` com a forma como veio, no molde de `Candidate`; `NodeField` novo só na tarefa humana; sétima semântica com `stepAcceptsAgent()`; e a política ao alcance de quem abre a etapa (`RunStep`, `RunOpenSteps`, `RunOpenStep`, `ResumeEntry`), nula quando a versão é de semântica anterior.
2. **`process-document`**: leitura e gravação. O documento sem política sai idêntico, com teste.
3. **Validação**: `AgentPolicyRules`, no molde de `CandidateRules`, com as recusas de 1 a 9. Um teste por recusa e um do caso certo. "Sempre roda antes" usa o que o grafo já calcula.
4. **Publicação**: recusas de 10 a 12, com a leitura do `access` atrás de uma porta, pelo `AccessClient` que já existe, com o tempo limite dele. `access` fora do ar é `503 access_unavailable`, sem gravar.
5. **Comparação de revisões, simulação, duplicação e restauração** aceitam a política: um teste de cada.
6. **Exemplo do piloto** (2.7): a cópia do pedido de compra com a etapa "Triar finalidade" entre o pedido e a aprovação, como massa de teste. Ela valida e simula.
7. **Observabilidade** e **documentação** (`README.md`, `AGENTS.md`, ADR 0043 pela semântica e ADR 0058 pelo campo).

A lib `packages/agent-profiles` já existe: use-a, sem mudar. Se faltar algo nela, diga no retorno.

Retorno em `retornos/politica-processo.md`.
