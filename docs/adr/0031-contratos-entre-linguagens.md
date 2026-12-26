# ADR 0031: Contratos entre linguagens

- **Status**: Aceito
- **Data**: 2026-12-02

## Contexto

O backend de processos tem quatro serviços em Java, um worker em Go e o painel em TypeScript ([ADR 0027](./0027-linguagens-do-backend-de-processos.md), [ADR 0030](./0030-fronteira-dos-servicos-de-quadros-e-processos.md)). Eles se falam por dois caminhos: HTTP (painel, pelo BFF, para os serviços; consultas de leitura entre serviços) e mensagens (comandos, eventos e atividades do motor, pelo [ADR 0024](./0024-consulta-entre-servicos-e-operacoes-por-mensagem.md)). Cada caminho precisa de um contrato com uma fonte só, legível pelas três linguagens, e de uma regra de evolução.

O `access` já gera o OpenAPI das rotas no build e o versiona em `openapi/openapi.yaml`. O Ajv 8 está no catálogo do pnpm, e o Java usa Jackson 2.

## Decisão

- **HTTP (`/v1`)**: o OpenAPI de cada serviço é **gerado do código** no build e versionado em `apps/backend/<serviço>/openapi/openapi.yaml`, como no `access`. Uma mudança de rota aparece no diff do PR. O contrato do painel é esse, e o mock do [ADR 0018](./0018-contrato-openapi-e-mock-da-api-do-backoffice.md) saiu por etapas, como o [ADR 0028](./0028-retirada-do-motor-e-do-localstorage-do-painel-por-etapas.md) definiu.
- **Mensagens**: comandos, eventos e atividades são descritos em **JSON Schema 2020-12**, um arquivo por mensagem e versão, com o nome `<nome>.v<n>.json`.
  - Compatível: acrescentar campo opcional na mesma versão.
  - Incompatível (tirar ou renomear campo, mudar tipo, tornar obrigatório): versão nova (`v<n+1>`), e as duas convivem enquanto houver produtor ou consumidor da antiga.
  - Valor novo num enum do esquema (o `nodeKind` do `task.dispatched.v1` ganhou `for-each` e depois `compensation`): o consumidor que lê o campo por um enum recusaria o valor que não conhece, então ele entra na mesma versão só quando produtor e consumidor mudam juntos, na mesma entrega, sem implantação com versões misturadas (hoje só há o Floci). Se um consumidor puder ficar para trás, o valor novo é versão nova, como na mudança incompatível.
  - Forma nova num valor de formulário (`values` do `task.decided.v1` ganhou a lista e as linhas de um grupo, do [ADR 0041](./0041-listas-laco-declarado-e-para-cada.md), e a referência de um arquivo, do [ADR 0053](./0053-arquivos-do-formulario-no-s3.md)): segue a mesma regra do valor de enum. A forma só aparece no campo do tipo novo, e quem lê os tipos anteriores não a encontra.
  - O objeto nos `values` de `run.message-requested.v1`, `run.message-publication-requested.v1` e `run.signal-publication-requested.v1` segue a mesma regra: entrou na mesma versão, com produtor e consumidor na mesma entrega, e o `run-worker` é implantado antes do `run` e do `integration`.
- **Onde os esquemas moram**: no projeto Nx `contracts`, em `packages/contracts` (gerado pelo `@nx/js:library`; o build só compila a conferência que o `validate` roda), com cada esquema em `schemas/<nome>.v<n>.json` e `$id` `urn:process-platform:contracts:<nome>.v<n>`, e os exemplos em `examples/<nome>.v<n>/valid/` e `invalid/`. O target `validate` (no CI pelo `nx affected`) e os testes do projeto compilam cada esquema no Ajv 8 em modo estrito e exigem que os exemplos válidos passem e os inválidos falhem. Hoje ele tem os eventos do `board` (`card.created.v1` e `card.moved.v1`), as mensagens da execução de processos entre `board`, `run` e `task`, listadas no [ADR 0040](./0040-topologia-de-mensagens-da-execucao.md), e o `workspace.deleted.v1` do `access` para o `run` ([ADR 0046](./0046-exclusao-de-workspace-e-evento-do-access.md)); os comandos internos de um serviço ficam fora dele.
  - Cada esquema se basta: o envelope do ADR de outbox se repete em cada arquivo, sem `$ref` entre arquivos, e um teste confere que ele é o mesmo em todos.
  - `format` é só anotação; o formato é conferido por `pattern`, que o Ajv e o validador do Java aplicam do mesmo jeito.
  - O objeto não é fechado (`additionalProperties`), para o campo opcional novo ser compatível sem trocar a versão.
- **Como chegam a cada linguagem**:
  - Java: o projeto `contracts` é lido como recurso pelos serviços, e a validação na fronteira usa `com.networknt:json-schema-validator` da linha 2.x, que trabalha com o Jackson 2 do repositório; o publicador da lib `outbox` lê e valida cada mensagem contra o esquema antes de enviá-la ao barramento, e `board`, `run`, `task` e `access` publicam por ele;
  - Go: um target do projeto `contracts` copia os esquemas para dentro do módulo do worker, porque o `go:embed` não lê fora do módulo; a validação usa uma biblioteca de JSON Schema para Go, escolhida na entrega que criar o worker;
  - painel: não lê os esquemas de mensagem; fala com os serviços só por HTTP, pelo BFF.
- O envelope comum das mensagens (identificadores, correlação, workspace) e a deduplicação ficam no ADR de outbox, eventos e idempotência.

Alternativas que ficaram de fora: OpenAPI escrito à mão antes do código (duas fontes, que divergem); esquemas dentro de um serviço, com cópia manual para o worker (sem dono claro, e a cópia se perde).

## Consequências

- **Ganhos**: uma fonte por contrato, mudança visível no diff, a mesma regra de evolução para Java e Go, e validação na fronteira de cada serviço.
- **Custos e riscos**: a geração do OpenAPI depende do build do serviço; o target de cópia para o Go precisa rodar antes do build do worker; esquemas em duas versões convivendo exigem limpeza quando a antiga não tiver mais uso.
- **Gatilho de revisão**: necessidade de contrato assíncrono documentado para fora do repositório (AsyncAPI) ou de interoperar com outro formato de evento (CloudEvents).
