# ADR 0033: Isolamento por workspace e autorização nos serviços

- **Status**: Aceito
- **Data**: 2026-12-03

## Contexto

A plataforma é multi-tenant: uma pessoa participa de vários workspaces, e nenhum dado de um workspace pode vazar para outro. O `access` é o dono das pessoas, dos workspaces, dos papéis e das permissões ([ADR 0021](./0021-identidade-com-cognito-e-servico-access.md)); o `backoffice-bff` guarda a sessão e chama os serviços com o `Bearer` da pessoa ([ADR 0023](./0023-api-do-painel-pelo-bff-e-barreira-de-login-no-servidor.md)). Os serviços `board`, `process`, `run` e `task` ([ADR 0030](./0030-fronteira-dos-servicos-de-quadros-e-processos.md)) precisam saber, a cada pedido, quem é a pessoa e o que ela pode fazer no workspace. Entre serviços vale o [ADR 0024](./0024-consulta-entre-servicos-e-operacoes-por-mensagem.md): consulta de leitura é permitida.

O `GET /me` do `access` já devolve os workspaces e as permissões da pessoa.

## Decisão

- **Workspace na rota e na chave**: toda rota dos serviços é `/v1/workspaces/{workspaceId}/...`, inclusive a de um item (`/v1/workspaces/{w}/cards/{id}`). Todo item carrega o `workspaceId`, e a chave de todo dado começa por ele. Item de outro workspace responde `404`, sem revelar que existe.
- **Autenticação**: cada serviço valida o JWT com `quarkus-oidc`, configurado pelo ambiente como no `access`; sem token válido, `401`.
- **Pessoa e permissões**: cada serviço tem uma porta `Grants`, no núcleo, que responde quem é a pessoa (o ID interno) e quais permissões ela tem no workspace do pedido. O adaptador consulta o `access` a cada comando, com prazo curto e cache só dentro da requisição; nenhuma permissão fica guardada entre pedidos, então uma permissão retirada vale na hora.
  - Pedido que vem do painel: a consulta leva o `Bearer` da própria pessoa.
  - O que roda sem pessoa (worker do motor, reconciliadores): a consulta usa uma credencial do próprio serviço, de cliente do provedor de identidade (credenciais de cliente), e o serviço consultado a autoriza pelo escopo do token, só nas rotas de leitura que esse escopo libera; a máquina não é membro de workspace, e uma rota no `access` só repetiria o escopo. O primeiro caso é o worker do `run` lendo as versões publicadas no `process`, com o escopo `process-platform-services/processes.read` ([ADR 0040](./0040-topologia-de-mensagens-da-execucao.md)).
- **Outra pessoa do workspace**: quando o comando aponta para outra pessoa (o responsável do cartão, no `board`), o serviço guarda o ID interno dela e confere, a cada comando e depois da permissão de quem pede, se ela participa do workspace agora, por uma porta própria do núcleo (`People`, no `board`) que consulta o `GET /workspaces/{id}/members/{personId}` do `access`, com o `Bearer` de quem pede e o mesmo prazo; o `404` é "não participa". No `task`, a mesma consulta traz também os papéis e os agrupamentos da pessoa ([ADR 0058](./0058-diretorio-do-espaco-e-candidatos-da-tarefa.md)). Sem projeção, o serviço não sabe quando alguém sai do workspace: o dado que já aponta para essa pessoa fica até ser mudado, e quem o mostra procura o nome nos membros do workspace.
- **Checagem a cada uso**: todo comando e toda leitura conferem o workspace e a permissão antes de tocar no dado; sem permissão, `403`. A checagem fica no serviço, nunca no painel nem no BFF.
- **Mensagens**: todo evento e todo comando levam o `workspaceId` no envelope ([ADR 0032](./0032-outbox-eventos-e-idempotencia.md)), e o consumidor confere o workspace do agregado antes do efeito. No motor, execuções e agendas levam o `workspaceId` como atributo de busca ([ADR 0029](./0029-motor-de-execucao-temporal-auto-hospedado.md)).
- **Falha do `access`**: comando que não consegue confirmar a permissão falha com erro controlado, sem efeito. No `task`, a consulta que calcula o `eligible` da resposta vem depois da gravação: se ela falha, a resposta é `500` com a mudança gravada, e repetir com a mesma `Idempotency-Key` devolve a tarefa (ADR 0058).

Alternativa que ficou de fora: projeção local de pessoas e permissões em cada serviço, alimentada por eventos do `access`. Tira a dependência em tempo de execução, mas exige outbox e publicador no `access` e consumidores em cada serviço desde a primeira entrega, e a permissão retirada demora a valer.

## Consequências

- **Ganhos**: isolamento verificável em três pontos (rota, chave e checagem), permissão sempre atual, e a regra de acesso continua só no `access`.
- **Custos e riscos**: os serviços dependem da disponibilidade do `access` e somam a latência dele a cada comando, e por isso ele roda em container, com duas instâncias ou mais ([ADR 0066](./0066-access-no-ecs.md)); o worker sem pessoa precisa de credencial própria, com escopo, e de rotas de leitura que conferem esse escopo.
- **Gatilho de revisão**: latência ou volume de consultas ao `access` que justifique a projeção local, que entra trocando só os adaptadores das portas `Grants` e `People`; a projeção também deixaria o serviço saber da saída de uma pessoa do workspace.

## Adendo (17/12/2026): credencial de máquina na entrada externa

Este adendo acrescenta uma exceção e não altera as decisões acima.

- A rota de entrada externa do `integration` (`POST /v1/workspaces/{workspaceId}/inbound-integrations/{integrationId}/events`, [ADR 0048](./0048-servico-de-integracoes-webhooks-e-entrada-externa.md)) aceita credencial de máquina (`client_credentials`) de um app client ligado a UMA integração e a UM workspace. A ligação é a linha da tabela de integrações que guarda o `client_id`, e é conferida a cada pedido, não só na validação do token. Client sem linha ativa, ou ligado a outra integração ou a outro workspace, é recusado sem efeito.
- Essa credencial é de quem chama de fora, e não de um serviço: não vale para as rotas dos serviços e não substitui a permissão da pessoa. O escopo é `process-platform-services/integrations.ingest`, criado em L1.
- Para a regra de credencial de máquina, a exceção não muda a leitura entre serviços: ela continua restrita às rotas de leitura que o escopo libera. A entrada externa é a única rota de escrita que aceita credencial de máquina, e a checagem própria dela é o vínculo entre client, integração e workspace a cada pedido. Outra rota de escrita com credencial de máquina exige novo adendo.

## Adendo (23/12/2026): clientes de máquina da conferência de campo

Este adendo acrescenta três clientes de máquina e não altera as decisões acima ([ADR 0054](./0054-conferencia-de-campo-por-api-externa.md)).

- O `activity-worker` ganha o próprio cliente de máquina, para ler a conexão no `process`. O `process` passa a aceitar dois clientes de máquina, o do `run` e o do `activity-worker`, cada um só nas rotas de leitura que o escopo dele libera.
- O `task` ganha um cliente de máquina com um escopo só, `process-platform-services/connections.check`, que libera as rotas `POST /v1/workspaces/{workspaceId}/field-checks` e `field-check-batches` do `activity-worker`. O `run` ganha um cliente próprio, só com esse escopo, para conferir na resolução de um incidente. As rotas recusam qualquer outro cliente e o token de pessoa.
- Essas rotas usam `POST`, mas são de consulta: a permissão da pessoa já foi conferida pelo `task` ou pelo `run`, e elas não mudam o estado de nenhum serviço. A entrada externa continua a única rota de escrita que aceita credencial de máquina.

## Adendo (25/12/2026): o `run` consulta o diretório do `access`

Este adendo acrescenta uma rota de leitura com credencial de máquina e não altera as decisões acima.

- O candidato de uma tarefa pode sair de uma expressão do desenho ("o gestor da unidade de quem pediu"). Quem o acha é o worker do motor, que roda sem pessoa: ele chama `POST /workspaces/{id}/directory-resolutions` do `access` com o cliente de máquina do `run`, que ganha o escopo `process-platform-services/directory.read`.
- A rota usa `POST` porque o e-mail da pessoa vai no corpo, e não no caminho, que sai no trace e no log do gateway. Ela não muda nada e só devolve ids, do workspace do pedido.
- No `access`, o token de máquina tem um tenant próprio do `quarkus-oidc`, escolhido pelo caminho, porque os claims conferidos são outros: o client e o escopo de leitura, e não uma pessoa. Cada token vale só nas rotas dele: o da pessoa é recusado nessa, e o de máquina, em todas as outras.
- **Alternativa recusada**: tirar a exigência do perfil do tenant padrão e filtrar as rotas por anotação, como no `process`. O perfil passaria a ser lido em cada rota da pessoa, e uma rota nova sem a anotação certa ficaria aberta ao token errado.

## Adendo (30/12/2026): situação do workspace com credencial de máquina

Este adendo acrescenta uma rota de leitura com credencial de máquina e não altera as decisões acima.

- O efeito que roda sem pessoa (entrada externa, webhook, agenda, cartão por evento, início de execução) confere, na hora de acontecer, se o workspace ainda existe ([ADR 0046](./0046-exclusao-de-workspace-e-evento-do-access.md)). Quem pergunta é o próprio serviço, em `GET /workspaces/{id}/status` do `access`.
- O `board` e o `integration` ganham, cada um, o próprio cliente de máquina, só com o escopo `process-platform-services/workspaces.status`. O do `run` ganha esse escopo além dos que já tem. O escopo é novo, e não o `directory.read`, para que quem só precisa da situação não leia o diretório.
- O `access` passa a aceitar uma lista de clientes de máquina (`ACCESS_MACHINE_CLIENT_IDS`) e confere o escopo por rota.
- A resposta diz só se o workspace existe: `204` ou `404` com o código `not_found`. Um `404` sem esse código é falha da consulta, e não exclusão.

## Adendo (30/12/2026): falha da consulta ao `access`

Este adendo define o que o serviço responde quando a consulta falha e não altera as decisões acima.

- Depois da repetição, a falha é traduzida num ponto só (`packages/rest-errors`): `401` continua `401 unauthenticated`; `403` sai `403` com o código que o `access` mandou; `404` sai `403 forbidden`; todo o resto (outro erro, `5xx`, rede, prazo, corpo ilegível) sai `503 access_unavailable`. O `503` separa a falta de resposta da recusa: o painel pede para tentar de novo, em vez de dizer que não há permissão.
- A indisponibilidade deixa a linha `Access unavailable` (`WARN`) e a medida `AccessUnavailable`, uma vez por pedido, e tem o alerta `access-indisponivel` no Grafana local.
- O `run-worker`, que consulta o diretório sem pessoa, não recusa: sem resposta (`401`, `429`, `5xx`, rede ou prazo), a etapa espera o `access` voltar, com a linha e a medida no começo da espera. A recusa (`400`, `403`, `404`) continua esgotando as tentativas e abrindo a etapa sem candidatos.

## Adendo de 31/12/2026: agentes operadores

O agente operador é uma identidade do espaço sem papel nem permissão, e a tarefa que ele executa é autorizada por uma concessão do `task`, e não pelo catálogo de permissões ([ADR 0067](./0067-agentes-operadores.md)). Nenhuma permissão nova entrou para ele: cadastrar pede `workspace:manage`, e encaminhar e retomar seguem as regras de quem responde pela tarefa, mais a supervisora do agente. A regra de isolamento vale igual: o agente existe num espaço só, e o identificador dele em outro espaço responde `404`.
