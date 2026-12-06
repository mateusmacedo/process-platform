# apps/frontend/backoffice-mock

Contrato da API do painel [`apps/frontend/backoffice`](../backoffice/README.md) e o servidor de mock dela. O contrato é o [`openapi.yaml`](./openapi.yaml) (OpenAPI 3.1). O mock é o [Mockoon CLI](https://mockoon.com/cli/) (MIT, versão fixada no `docker-compose.yml`) rodando em container, com estado em memória.

O backend real fica para outra fase. Até lá, o painel fala com este mock, pelo `backoffice-bff`, e o contrato é a referência para os dois lados. O mock é só HTTP: não emula serviço da AWS e não faz parte do [`infra/local`](../../../infra/local/README.md), onde o Floci continua sendo o único ambiente AWS virtualizado.

Pré-requisitos: Docker com Compose v2 e, para o `smoke`, `curl`.

## Subir e parar

Os comandos rodam pelo Nx, sem cache:

```bash
pnpm nx run backoffice-mock:up        # sobe o container e espera ficar saudável
pnpm nx run backoffice-mock:status    # situação do container
pnpm nx run backoffice-mock:logs      # segue os logs (uma linha JSON por requisição)
pnpm nx run backoffice-mock:reset     # volta os dados ao estado inicial, sem reiniciar
pnpm nx run backoffice-mock:smoke     # fumaça contra o container no ar
pnpm nx run backoffice-mock:down      # para e remove o container
pnpm nx run backoffice-mock:test      # testes de conformidade, sem container
pnpm nx run backoffice-mock:validate  # compose, scripts e .env, sem container
pnpm nx run backoffice-mock:generate-environment  # regrava o arquivo do Mockoon
```

Use sempre a forma `nx run projeto:target`: `nx reset` e `nx generate` são comandos do próprio Nx e não chamam os targets deste projeto.

O `smoke` confere, pelo endereço publicado, cada comportamento descrito abaixo e imprime o código de cada resposta. Ele volta os dados ao estado inicial no começo e no fim: não rode com dados que você queira manter no mock.

O `test` e o `validate` não precisam do container e rodam no CI com os outros projetos. O `smoke` precisa dele no ar, por isso tem nome próprio e fica fora do `nx affected -t validate`.

## Endereço e variáveis

O mock responde em `http://127.0.0.1:4010`, publicado só em loopback. O painel não o chama direto: ele usa `/panel-api/*` na própria origem, e o `backoffice-bff` leva ao mock só as definições de processo, porque o quadro vai para o serviço `board` (`PANEL_API_BASE_URL`, que no modo HTTP local o `scripts/local-env.sh` aponta para `http://127.0.0.1:4010`; [guia](../../../docs/guides/backoffice-api.md)). No e2e, quem faz esse papel é um repasse no navegador, sem BFF.

Sem `.env`, o compose usa os padrões abaixo; para mudar, copie `.env.example` para `.env` (ignorado pelo git).

| Variável                      | Efeito                                                   | Padrão             |
| ----------------------------- | -------------------------------------------------------- | ------------------ |
| `BACKOFFICE_MOCK_PORT`        | Porta do host                                            | `4010`             |
| `BACKOFFICE_MOCK_ADMIN_TOKEN` | Token da API administrativa do Mockoon, local e fictício | `local-mock-token` |

## Contrato

Cada recurso é um documento inteiro, com `id` e `revision`. O painel gera os ids, lê o documento, altera no navegador e grava o documento inteiro de volta.

| Operação                        | Resposta de sucesso               |
| ------------------------------- | --------------------------------- |
| `GET /boards`                   | 200, lista de quadros             |
| `POST /boards`                  | 201, com `ETag`                   |
| `GET /boards/{id}`              | 200, com `ETag`                   |
| `PUT /boards/{id}`              | 200, com `ETag`; exige `If-Match` |
| `DELETE /boards/{id}`           | 204                               |
| `GET /process-definitions`      | 200, lista de definições          |
| `POST /process-definitions`     | 201, com `ETag`                   |
| `GET /process-definitions/{id}` | 200, com `ETag`                   |
| `PUT /process-definitions/{id}` | 200, com `ETag`; exige `If-Match` |

O catálogo de processos só arquiva, então não existe `DELETE` de definição.

A concorrência é otimista. A leitura de um documento e toda gravação devolvem `ETag: "<revision>"`. O `PUT` leva `If-Match: "<revisão lida>"` e, no corpo, `revision` igual à revisão lida mais 1; o `POST` leva `revision` 1. Toda recusa vem em `application/problem+json`. O mock confere a gravação nesta ordem:

| Situação                                                              | Resposta |
| --------------------------------------------------------------------- | -------- |
| `PUT` sem `If-Match`                                                  | 428      |
| Documento que não existe (`GET`, `PUT` ou `DELETE`)                   | 404      |
| `If-Match` diferente da revisão gravada                               | 412      |
| Corpo que não é JSON                                                  | 400      |
| Corpo sem os campos obrigatórios do nível de cima do documento        | 422      |
| `id` do corpo diferente do endereço, ou `id` que já existe no `POST`  | 422      |
| `revision` que não é a esperada (1 no `POST`, a lida mais 1 no `PUT`) | 422      |

## Dados iniciais

O mock sobe com um conjunto de demonstração: o back office de uma loja de móveis, com as mesmas pessoas e os mesmos processos nos três quadros. Tudo começa na revisão 1.

| Processo                                      | O que demonstra                                                                                                                                                                                                  |
| --------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Pedido de compra (`process-1`, versões 1 e 2) | Regra de alçada pelo valor, aprovação com exceção de prazo, cotação e orçamento em paralelo, subprocesso de pagamento com dados e, na versão 2, o registro de patrimônio só quando a compra é de bem patrimonial |
| Admissão de colaborador (`process-2`)         | Início por mensagem, decisão inclusiva com caminho padrão, tarefa automatizada, mensagem, temporizador e o patrimônio do equipamento no envio e no termo de recebimento                                          |
| Reclamação de cliente (`process-3`)           | Espera por evento com prazo, decisão de uma pessoa, valor inicial calculado e exceção de erro no estorno                                                                                                         |
| Relatório mensal de compras (`process-4`)     | Início agendado, sem raias, com volta para correção                                                                                                                                                              |
| Desligamento de colaborador (`process-5`)     | Acessos, equipamento e rescisão em paralelo, com a devolução conferida pelo número de patrimônio                                                                                                                 |

Juntos, os processos usam todos os tipos de bloco do editor, e todo caminho de toda versão publicada tem um card que passou por ele ou está parado nele. Os quadros são Compras (`board-1`, o que o painel abre), Pessoas (`board-2`) e Atendimento (`board-3`): cada card é um caso de um processo, parado num ponto diferente ou já encerrado, e alguns cards são trabalho sem processo. No quadro de Compras, os cards têm os tipos "Pedido" e "Negociação", e o relatório e o termo ficam no tipo padrão.

As colunas são as mesmas nos três quadros e dizem o **estado do trabalho**, não a fase de um processo:

| Coluna       | O que o card está fazendo ali                                                          |
| ------------ | -------------------------------------------------------------------------------------- |
| A fazer      | Ninguém começou: o card acabou de chegar ou está bloqueado por outro                   |
| Em andamento | A equipe do quadro tem o que fazer no card agora                                       |
| Aguardando   | O card depende de alguém de fora da equipe, de um prazo ou de outro card               |
| Concluído    | A execução terminou (a regra do quadro traz o card para cá) ou o trabalho foi entregue |

Por isso o mesmo quadro recebe cards de processos diferentes, como as admissões e os desligamentos em Pessoas, e cards sem processo. Onde o processo está aparece no selo e no painel do card, e não na coluna.

O que um processo produz é o que o outro pede. O número de patrimônio nasce no registro da compra, vai para o termo de recebimento da admissão e volta na devolução do desligamento:

| Situação                            | Card                         | O que mostra                                                                                                          |
| ----------------------------------- | ---------------------------- | --------------------------------------------------------------------------------------------------------------------- |
| Compra de bem patrimonial concluída | CMP-11, notebook do analista | O Financeiro registrou `PAT-2026-0517`, o mesmo número do termo que o analista assinou no primeiro dia (PES-2)        |
| Compra de serviço concluída         | CMP-12, impressão do termo   | A decisão automática pulou o registro, e a compra encerrou no recebimento                                             |
| Compra recebida, ainda sem número   | CMP-9, estantes do depósito  | Parada em "Registrar no patrimônio": só encerra quando o Financeiro etiquetar                                         |
| Compra ainda na diretoria           | CMP-1, notebooks             | O envio do notebook da designer (PES-8) pede o patrimônio e espera esta compra                                        |
| Desligamento concluído              | PES-6, vendedor              | O notebook `PAT-2025-0311` voltou conferido pelo número, com defeito; por isso não havia equipamento livre no estoque |
| Desligamento em andamento           | PES-7, atendente             | A rescisão já foi calculada; acessos e equipamento ficam para o último dia                                            |

O motor não liga uma execução à outra: quem trabalha digita o número na etapa que o pede, e a relação entre os cards mostra de onde ele vem.

Os três quadros contam a mesma história, e **todo card se relaciona com pelo menos um card de outro quadro** ([ADR 0020](../../../docs/adr/0020-relacao-entre-cards-de-quadros-diferentes.md)):

| Ligação                                | Exemplo                                                                                                                                                     |
| -------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Compras atende às admissões            | Os notebooks (CMP-1) e as licenças (CMP-3) são da designer remota (PES-3); o notebook (CMP-11) e as cadeiras (CMP-2) são do analista financeiro (PES-2)     |
| Compras atende às reclamações          | Frete (CMP-7), caminhão recusado (CMP-5) e embalagens (CMP-8) respondem aos atrasos e riscos de entrega                                                     |
| Reclamações geram admissões            | O conferente do depósito (PES-4) vem da cadeira mal montada (ATD-1) e do sofá trocado (ATD-2)                                                               |
| Pessoas ajuda o atendimento            | O analista financeiro novo (PES-2) confere a cobrança em duplicidade (ATD-5)                                                                                |
| Desligamentos mexem nos outros quadros | O notebook devolvido com defeito (PES-6) entra na compra dos notebooks (CMP-1); as respostas prontas (ATD-7) mudam de mãos com a saída da atendente (PES-7) |
| O guia de boas-vindas liga os três     | O termo impresso (CMP-12) segue o modelo do guia (PES-5), que também ensina os cuidados com tecido da poltrona (ATD-8)                                      |

As relações dos exemplos ficam em `apps/frontend/backoffice/src/app/(painel)/quadro/demo/demo-links.ts`.

Os arquivos [`seed/process-definitions.json`](./seed/process-definitions.json) e [`seed/boards.json`](./seed/boards.json) são **gerados pelo código do painel**: os desenhos passam pelo compilador de roteiros, e os quadros são montados com as mesmas funções da tela, na ordem do roteiro de cada card. Não edite à mão. Para mudar os exemplos, altere `apps/frontend/backoffice/src/app/(painel)/processos/demo` (processos) ou `apps/frontend/backoffice/src/app/(painel)/quadro/demo` (quadros) e regrave, nesta ordem, porque os quadros leem os roteiros do arquivo dos processos:

```bash
UPDATE_SAMPLES=1 pnpm nx test backoffice --skip-nx-cache -- 'src/app/(painel)/processos/demo/demo-definitions.spec.ts'
UPDATE_SAMPLES=1 pnpm nx test backoffice --skip-nx-cache -- 'src/app/(painel)/quadro/demo/demo-boards.spec.ts'
pnpm exec biome format --write apps/frontend/backoffice-mock/seed
pnpm nx run backoffice-mock:generate-environment
```

Os dados não podem conter `{{`, que o Mockoon executaria como template. O container só lê os dados novos depois de reiniciado (`down` e `up`).

Os testes de ponta a ponta não dependem deste conjunto: cada teste troca as duas coleções pela base própria do e2e (`apps/frontend/backoffice-e2e/src/support/baseline`).

## Voltar ao estado inicial

O estado fica em memória. Ele volta aos dados iniciais de três formas:

- `pnpm nx run backoffice-mock:reset`;
- `POST /mockoon-admin/data-buckets/purge` com `Authorization: Bearer <BACKOFFICE_MOCK_ADMIN_TOKEN>` (sem o token, 401), que é o que o `reset` e os testes de ponta a ponta usam;
- reiniciar o container.

## Cenários de teste

O cabeçalho `X-Mock-Scenario` simula lentidão e falha. Ele é só do mock e fica fora do contrato.

| Valor         | Efeito                                                             |
| ------------- | ------------------------------------------------------------------ |
| `slow`        | A resposta de sucesso demora 1,5 s; as recusas continuam imediatas |
| `error`       | 500 com Problem Details, sem ler nem gravar nada                   |
| `unavailable` | 503 com Problem Details, sem ler nem gravar nada                   |

## Operações só do mock

Ficam fora do contrato e existem para os testes e para a operação do container:

- `GET /health`: 200 enquanto o servidor está no ar; é o que o healthcheck do container chama.
- `PUT /boards` e `PUT /process-definitions`: trocam a coleção inteira pela lista de documentos do corpo. Servem para semear um teste numa chamada só, depois do purge. Corpo que não é lista de documentos: 422.
- `/mockoon-admin/*`: a API administrativa do Mockoon, protegida pelo token.

`PATCH`, `DELETE` de uma coleção e `DELETE` de definição são recusados com 405, porque a rota do Mockoon aceitaria mais do que o contrato prevê.

## Arquivo de ambiente do Mockoon

O [`mockoon/environment.json`](./mockoon/environment.json) é **gerado**: não edite à mão. Quem o monta é o `src/mockoon-environment.mjs`, a partir dos dados de `seed/`, do contrato e das respostas em `src/mockoon-refusals.mjs` (recusas) e `src/mockoon-responses.mjs` (sucessos). Depois de mudar qualquer um deles, rode `pnpm nx run backoffice-mock:generate-environment`; o `test` falha enquanto o arquivo versionado estiver desatualizado.

## Testes de conformidade

O `pnpm nx run backoffice-mock:test` roda sem container e confere que:

- o contrato é um OpenAPI 3.1 válido, e todo corpo descrito tem exemplo que valida contra o schema;
- os dados iniciais e toda amostra de `samples/*.json` validam contra os schemas do contrato e não usam campo que o contrato não descreve;
- toda operação do contrato tem rota no arquivo do Mockoon, e o arquivo versionado é o que o gerador produz;
- o compose fixa a imagem por digest, publica só em loopback e tem toda variável no `.env.example`.

Os schemas seguem os tipos do painel e não são mais restritos que a leitura dele: o contrato aceita campo a mais, não confere `format` e deixa aberto o que o painel lê de forma aberta, como os registros do histórico do card.

### Amostras gravadas pelo painel

A pasta `samples/` é gravada pelos testes do painel, com documentos produzidos pelo código dele, e não à mão. É assim que uma mudança de formato no painel aparece aqui como falha de contrato.

| Amostra                            | Teste do painel que a monta, em `apps/frontend/backoffice/src` | O que ela traz                                                                                                                                                                                                                        |
| ---------------------------------- | -------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `board-document.json`              | `app/(painel)/quadro/model/board-document-sample.spec.ts`      | Um quadro de compras em uso: card que executa a versão publicada do "Pedido de compra" da outra amostra, card filho de etapa, dependência, as regras do quadro, anexos, comentário, card arquivado e relação com card de outro quadro |
| `process-definition-document.json` | `shared/process/definition-document-sample.spec.ts`            | Um processo com versão publicada e rascunho alterado depois dela, com aprovação, campos por etapa, decisão, paralelo e subprocesso                                                                                                    |

A amostra é conferida dos dois lados:

| Quem confere                  | O que confere                                                                                 |
| ----------------------------- | --------------------------------------------------------------------------------------------- |
| O teste da amostra, no painel | O documento que o código do painel monta hoje é igual ao arquivo, e o painel o relê sem perda |
| O `test` deste projeto        | O arquivo valida contra o schema do contrato e não usa campo que o contrato não descreve      |

Quando um dos dois falha:

| Falhou                               | Significa                                    | O que fazer                                                                             |
| ------------------------------------ | -------------------------------------------- | --------------------------------------------------------------------------------------- |
| O teste da amostra, no painel        | O painel passou a gravar outro formato       | Se a mudança é de propósito, regrave a amostra, como abaixo. Se não é, corrija o painel |
| O `test` deste projeto, numa amostra | O contrato não descreve o que o painel grava | Mude o `openapi.yaml`, com exemplo, e o mock se for o caso. Não corrija a amostra à mão |

Para regravar, rode o teste da amostra com `UPDATE_SAMPLES=1`, formate o arquivo e confira o contrato:

```bash
# amostra do quadro
UPDATE_SAMPLES=1 pnpm nx test backoffice --skip-nx-cache -- 'src/app/(painel)/quadro/model/board-document-sample.spec.ts'
pnpm exec biome format --write apps/frontend/backoffice-mock/samples/board-document.json

# amostra da definição de processo
UPDATE_SAMPLES=1 pnpm nx test backoffice --skip-nx-cache -- src/shared/process/definition-document-sample.spec.ts
pnpm exec biome format --write apps/frontend/backoffice-mock/samples/process-definition-document.json

pnpm nx run backoffice-mock:test
```

O teste compara o conteúdo, e não o texto do arquivo, então a formatação do Biome não o faz falhar. A mensagem de falha do teste da amostra repete estes comandos.

## Limites em relação a um backend real

- **A revisão vem do cliente.** O mock confere o `If-Match` e exige `revision` igual à gravada mais 1, mas grava o número que veio no corpo. O backend real precisa atribuir a revisão ele mesmo.
- **Só o nível de cima do documento é validado.** O conteúdo de `board` e de `definition` é gravado como veio. O backend real valida o corpo inteiro contra o contrato.
- **Não há autenticação nem autorização.** O `Bearer` que o BFF manda é ignorado: validar o token fica para a API real. O CORS libera qualquer origem, o que só é aceitável porque a porta fica em loopback e os dados são fictícios.
- **A conferência e a gravação não são atômicas**, e o estado some quando o container reinicia.
- **`GET /boards` devolve os documentos inteiros**, e o contrato só garante o resumo de cada um.
- **Regra de negócio não é conferida**: nome repetido de quadro ou de processo, por exemplo, é barrado pelo painel, não pelo mock.
- **Duas respostas não seguem o Problem Details**: endereço sem rota (404 em HTML) e corpo acima de 20 MB (413 em texto), que vêm do próprio Mockoon.

## Atualizar a imagem

A imagem é fixada por tag e digest do índice multi-arch: atualize os dois juntos no `docker-compose.yml`. O formato do arquivo de ambiente muda entre versões maiores do Mockoon; depois de trocar a imagem, rode `pnpm nx run backoffice-mock:up` e `pnpm nx run backoffice-mock:smoke`.
