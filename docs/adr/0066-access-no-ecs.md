# ADR 0066: O access no ECS, atrás de uma API privada

- **Status**: Aceito
- **Data**: 2026-12-29

## Contexto

O `access` responde quem é a pessoa e o que ela pode fazer. O BFF e os serviços `board`, `process`, `run`, `task` e `integration` o consultam a cada comando, sem guardar a resposta ([ADR 0033](./0033-isolamento-por-workspace-e-autorizacao-nos-servicos.md)): é o serviço mais chamado da plataforma, e a latência dele entra em todos os pedidos.

Numa Lambda, cada pedido simultâneo ocupa um ambiente próprio, e cada ambiente novo paga a partida da JVM. O tráfego constante de um serviço central não aproveita o que a Lambda oferece (escalar a zero) e sofre o que ela cobra (a partida a frio, no caminho de todos).

O código já sobe como servidor HTTP com `-Pruntime=container` ([ADR 0008](./0008-adapters-de-runtime.md)). Faltavam a imagem, o lugar onde rodar e uma entrada que não abrisse o serviço para fora.

## Decisão

- **Onde roda**: o `access` roda em container no ECS, com o módulo `service-ecs`, num ambiente Terraform próprio de L4, o `infra-local-access`. Ele é separado do `services` porque tem de estar no ar antes do `process`, que o `run-worker` do `services` consulta.
- **Entrada**: uma HTTP API do API Gateway, com VPC Link até um balanceador interno. O balanceador só recebe do VPC Link, e o serviço só recebe do balanceador. O balanceador interno é da plataforma (L1) e serve a todos os serviços que saírem da Lambda; cada serviço tem o próprio listener, numa porta da faixa 9400 a 9499.
- **Rotas**: a API publica só as rotas do `openapi.yaml` do `access`, lido pelo Terraform. O `/health` do container não é publicado.
- **Endereço**: os parâmetros `access/api/base-url` e `access/api/id` passam do `serverless.yml` para o Terraform. O nome e o formato não mudam; quem consome faz um deploy novo, uma vez.
- **Quantidade**: no mínimo duas instâncias e no máximo seis, com escala automática pela CPU média (alvo de 60%). O Terraform não reescreve a quantidade que a escala escolheu.
- **Permissões**: a role da tarefa tem as mesmas ações, nos mesmos recursos, da role da Lambda.
- **Troca e volta**: a API tem duas integrações prontas, o container e a Lambda, e uma variável escolhe quem atende. Trocar é uma aplicação e não muda o endereço ([runbook](../runbooks/access-no-ecs.md)). O ambiente registra o destino no SSM (`access/api/traffic-target`), e aplicar de novo ou subir uma versão mantém quem está atendendo. A Lambda fica no ar até o container se provar com o código na `main` e sai na issue #311.
- **Observabilidade**: os traces e os logs seguem como estavam. O build de container liga também as medidas da JVM por instância, que alimentam o painel **Autorização** e o alerta de menos de duas instâncias no ar.

O `access-consumer` continua na Lambda: ele é acionado pelo stream da tabela, e não por pedido.

Alternativas que ficaram de fora:

- **Balanceador público da plataforma**: abriria para fora um serviço que só outros serviços chamam.
- **Cloud Map direto na API, sem balanceador**: tira a drenagem de conexões do balanceador, e a instância que está saindo ainda pode receber pedido.
- **Concorrência provisionada na Lambda**: tira a partida a frio, mas paga por ambiente parado e continua com um pedido por ambiente.
- **Rotas por prefixo** (`/{proxy+}`): publicaria método e caminho que o serviço não tem.

## Consequências

- **Ganhos**: nenhum pedido paga a partida da JVM; uma instância atende muitos pedidos ao mesmo tempo; a versão nova entra sem perda. Medido no Floci 2.7.0 com quatro clientes sem pausa: 4.189 pedidos durante a parada de uma instância e 4.875 durante uma versão nova, nenhum perdido (`pnpm nx run infra-local-access:prove`).
- **Custos e riscos**:
  - Duas instâncias ligadas o tempo todo, mais o balanceador interno.
  - A morte abrupta de uma instância (processo morto, sem drenagem) não é coberta pelo balanceador: no Floci, 129 de 916 pedidos falharam, quase todos nos primeiros 5 s, até ele tirar o alvo. Quem chama não repete a consulta hoje.
  - As medidas da JVM por OpenTelemetry são prévia de tecnologia no Quarkus: painel e alerta dependem delas, e o serviço não.
  - Na passagem de dono do endereço, há um intervalo sem o parâmetro no SSM, entre o deploy do `access` e a aplicação do ambiente. Quem já está no ar não é afetado; um deploy de consumidor nesse intervalo falha cedo, dizendo o que falta.
- **Só no Floci 2.7.0** (`WORKAROUND(floci-2.7.0)`, desligáveis por variável):
  - o trecho da API até o balanceador é HTTP, porque a API Gateway do emulador chama o listener por dentro do próprio container, sem TLS; na AWS é HTTPS, com o nome do certificado conferido;
  - a integração reescreve o caminho do pedido, porque o emulador repassa o estágio ao serviço no endereço `/_aws/execute-api/<id>/$default`.
- **O que o emulador não prova**: ele aceita o log de acesso da API privada, mas não grava as linhas; a recusa por rota e o erro da integração aparecem, no ambiente local, no log e no trace de quem chamou. Ele também não aplica security group nem o esquema interno do balanceador, e uma versão que sobe e cai depois pode ser dada por estável. Isso só se confere na AWS. A versão que não chega a subir (imagem ausente) faz a aplicação falhar e deixa a anterior no ar, sem perder instância (conferido no Floci 2.7.0).
- **Gatilho de revisão**: outro serviço de domínio sair da Lambda, o que reusa o balanceador interno e o módulo `private-http-api`; ou a consulta ao `access` virar projeção local (ADR 0033), que tira dele o tráfego que justificou o container.
