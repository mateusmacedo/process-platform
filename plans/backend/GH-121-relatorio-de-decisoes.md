# GH-121: relatório de decisões

## Decidido pelo mantenedor

- Preferência pela pilha da Grafana Labs, que ele já usa em outros projetos (22/12/2026, 19:45).
- Seguir pelos caminhos recomendados até todas as issues do tema entrarem na `main`, com cada escolha registrada (22/12/2026, 20:13).

## Herdado do plano do tema

Já escolhido pelo caminho recomendado na [#117](https://github.com/mateusmacedo/process-platform/issues/117), no plano e no relatório dela, e levado ao escopo desta issue:

- Só ambiente local; sem AWS real, alarmes, retenção longa, Loki, Prometheus nem instrumentação de serviço.
- Env `infra-local-observability` (L4), fora do provisionamento padrão, com alvos próprios para subir e descer.
- Um serviço ECS por componente, sem root e com nome no Cloud Map; imagens oficiais sem modificação, no ECR do Floci, fixadas por tag e digest (Collector contrib 0.160.0, Tempo 3.0.0, Grafana 13.2.1).
- Configuração do Tempo por um container que preenche o volume; dados efêmeros.
- Endereço OTLP no SSM (`observability/otlp/endpoint`); nenhuma Lambda depende dele como contrato obrigatório.
- Collector com limite de memória, lista de atributos permitidos, descarte de saúde e de consulta repetida, amostragem por variável (padrão 100), log `info` e sem exportador de depuração.
- Grafana pelo listener HTTPS que já existe, em `/grafana`, sem acesso anônimo e sem cadastro, com a senha no Secrets Manager e o datasource provisionado.

## Escolhidas pelo caminho recomendado

### Um módulo para a pilha

- **Opções**: 1) um módulo `observability-stack` com os três serviços; 2) um módulo por componente; 3) reusar o `service-ecs`.
- **Escolhida**: 1.
- **Por quê**: os três sobem e descem juntos e compartilham endereços e security group, e há um env só; o `service-ecs` não aceita `command`, `secrets`, `entryPoint` nem dois containers na tarefa (`modules/service-ecs/variables.tf`).

### Tipo de lançamento de cada serviço

- **Opções**: 1) `FARGATE` nos três; 2) `FARGATE` no Collector e no Grafana e `EC2` no Tempo, como na prova.
- **Escolhida**: 2.
- **Por quê**: o volume efêmero compartilhado entre os dois containers do Tempo só foi provado no Floci com `EC2` (prova da #117).

### Container que grava a configuração do Tempo

- **Opções**: 1) imagem do Node, como na prova (mais uma imagem); 2) imagem do Grafana, que já está na pilha e tem `sh`; 3) imagem derivada do Tempo.
- **Escolhida**: 2, com o volume montado em `/var/lib/grafana` (dono uid 472, modo 777, conferido com `docker run --rm`).
- **Por quê**: não acrescenta imagem e não modifica a do Tempo. A troca de imagem e de ponto de montagem não foi provada no Floci.

### Dados do Tempo sem volume

- **Opções**: 1) volume EFS (persiste); 2) volume da tarefa; 3) a camada do container.
- **Escolhida**: 3, no diretório `/var/tempo` da imagem.
- **Por quê**: o plano pede dados que somem com a tarefa, e o diretório já é do usuário do Tempo.

### Cobertura da lista de atributos

- **Opções**: 1) só o processador `redaction`; 2) `redaction` e um `transform` para o que ele não alcança.
- **Escolhida**: 2: o `transform` apaga a mensagem de status, o `trace_state` e os links, renomeia eventos que não são `exception` e refaz o nome do span HTTP com método e rota.
- **Por quê**: o `processor.go` do `redaction` 0.160.0 trata atributos de recurso, escopo, span e evento, e não a mensagem de status, o nome do evento nem os links.

### Erro no `transform` descarta o lote

- **Opções**: 1) `error_mode: ignore` (o trace passa sem a limpeza); 2) `propagate` (o lote é recusado).
- **Escolhida**: 2.
- **Por quê**: perder um trace local custa menos do que gravar um dado que a lista devia tirar.

### Chaves permitidas

- **Opções**: 1) famílias por padrão (`messaging.*`, `temporal.*`); 2) lista de chaves, uma a uma.
- **Escolhida**: 2, sem chave de id, com `error.type` e `exception.type` além do pedido.
- **Por quê**: um padrão deixaria passar `messaging.message.id` e similares; o tipo do erro, sem mensagem nem pilha, é o que permite ver a falha. Os nomes `temporal.*` que as bibliotecas emitem não foram conferidos (entram na instrumentação do Temporal).

### O que é saúde e consulta repetida

- **Opções**: 1) só as rotas de saúde; 2) saúde e a leitura de mudanças que o BFF repete no tempo real (`/v1/workspaces/{workspaceId}/changes`, ADR 0045).
- **Escolhida**: 2.
- **Por quê**: o plano do tema diz que saúde e consultas do tempo real ficam sem trace. As varreduras por minuto ficam para a instrumentação de cada serviço, que ainda não nomeia esses spans.

### Security group e repositórios na plataforma

- **Opções**: 1) um security group por componente; 2) um só para a pilha, com regra para si mesmo.
- **Escolhida**: 2, no env `platform`, e os três repositórios ECR pela lista `container_services`.
- **Por quê**: é o padrão do security group do Temporal (rede é fundação, L1) e dos espelhos do Temporal; um grupo só basta para três tarefas do mesmo env. As regras levam o contorno `000000000000/sg-...` para o segundo `plan` sair limpo.

### Senha do administrador do Grafana

- **Opções**: 1) senha em variável; 2) `ephemeral random_password` com `secret_string_wo`, como no `rds-postgres`.
- **Escolhida**: 2, no módulo, com o segredo apagado sem janela de recuperação.
- **Por quê**: a senha não entra no state nem no repositório, e o segredo morre com a pilha.

### Prioridade da rota do Grafana

- **Opções**: 1) dentro das faixas dos serviços (a partir de 100); 2) 1000, fora delas.
- **Escolhida**: 2 (a regra de caminho usa 1001).
- **Por quê**: as faixas de 10 por serviço são registradas em `services.auto.tfvars`, e a rota não é de um serviço.

### Endereço OTLP publicado

- **Opções**: 1) `host:porta`, como o do Temporal; 2) URL com `http://`.
- **Escolhida**: 2.
- **Por quê**: a variável `OTEL_EXPORTER_OTLP_ENDPOINT` dos SDKs recebe URL.

### Teste da lista de atributos sem o Floci

- **Opções**: 1) só o smoke, contra a pilha aplicada; 2) também um teste que roda o Collector da pilha num container descartável sem rede, lendo um trace de um arquivo.
- **Escolhida**: 2, com o mesmo arquivo de trace usado pelo smoke.
- **Por quê**: confere a configuração real antes do `apply` e em qualquer máquina; o exportador de depuração existe só no arquivo do teste.

### Links de span ficam como chegam

- **Opções**: 1) apagar os links no `transform`; 2) deixar os links e proibir atributo de link na instrumentação.
- **Escolhida**: 2 (troca de abordagem: a 1 falhou).
- **Por quê**: o Collector 0.160.0 recusa `set(span.links, [])` (`expects ptrace.SpanLinkSlice but got []interface {}`), o OTTL não tem contexto de link, e o `redaction` não trata links; além disso, o link é o que liga o consumidor de uma fila ao produtor. A lacuna fica registrada no ADR 0051.

### Um grupo de instruções por contexto no `transform`

- **Opções**: 1) uma lista só (contexto inferido); 2) um grupo para o span e outro para o evento.
- **Escolhida**: 2 (correção depois de falha no teste).
- **Por quê**: com `spanevent.name` na mesma lista, o contexto inferido foi o de evento, e o span sem evento saiu do Collector com o nome e o `trace_state` originais; o `test-redaction.sh` acusou a marca.

### Senha do admin no smoke

- **Opções**: 1) o `smoke.sh` ler o segredo no Secrets Manager, como o `cognito-smoke.sh`; 2) receber a senha por `GRAFANA_ADMIN_PASSWORD`, fornecida por quem roda.
- **Escolhida**: 2 (troca de abordagem: a proteção de segredos da máquina barrou a 1, e o bloqueio não foi contornado).
- **Por quê**: o script não toca no segredo, e quem roda escolhe como o fornece. Perde: o alvo `smoke` pede uma variável a mais.

### Publicação das imagens (23/12/2026)

- **Opções**: 1) alvo à parte, chamado à mão; 2) o `apply` depende do `images:push-floci`.
- **Escolhida**: 2. **Por quê**: o aceite pede que o `apply` do zero suba a pilha.

### Onde roda o teste que usa Docker (23/12/2026)

- **Opções**: 1) dentro do alvo `test`; 2) num alvo `validate-config` separado.
- **Escolhida**: 2. **Por quê**: o `test` entra no `affected` do CI, e o teste baixa a imagem do Collector, de cerca de 400 MB. Perde: o CI não roda o teste da lista de atributos; ele roda na máquina, antes do `apply`.

### Limpeza de links com o OTTL (23/12/2026)

- **Opções**: 1) `set(span.links, [])` no `transform`; 2) deixar os links como chegam.
- **Escolhida**: 2 (troca de abordagem). **Por quê**: o Collector recusou o tipo na 1, e a instrumentação do tema não cria link com atributo.

### A pilha no `local:destroy` (23/12/2026, 03:35)

- **Opções**: 1) incluir o `destroy` da pilha no começo do `local:destroy`; 2) deixar de fora e documentar a ordem.
- **Escolhida**: 1. **Por quê**: é o que o env `backoffice` já faz, também fora do `provision`; com a pilha no ar, o security group e o namespace do `platform` estariam em uso. Sem a pilha aplicada, o `destroy` não tem o que remover.

### Trace de teste numa linha só (23/12/2026, 03:57)

- **Questão**: depois de formatado pelo Biome, o `trace.json` passou a ter várias linhas, e o teste da lista de atributos parou de receber o trace.
- **Opções**: 1) tirar o arquivo da formatação; 2) manter o arquivo formatado e juntar as linhas no `render-fixture.sh`, com o `jq`.
- **Escolhida**: 2 (correção depois de falha). **Por quê**: não abre exceção no formatador, e o teste e o smoke usam o mesmo script. **Fonte**: `test-redaction.sh`, que falhou antes e passou depois.

### Memória da tarefa do Collector (23/12/2026, 04:05)

- **Questão**: o primeiro `apply` falhou com `No Fargate configuration exists for given values`: a tarefa do Collector pedia 256 MiB.
- **Opções**: 1) 512 MiB na tarefa, com o teto do container em 256; 2) `EC2` no lugar de `FARGATE`; 3) 512 MiB também no container.
- **Escolhida**: 1 (correção depois de falha). **Por quê**: é o menor tamanho que o Fargate aceita com 256 de CPU, e o `memory_limiter` segue protegido pelo teto do container. Um teste do módulo passa a fixar os tamanhos aceitos.

### Senha do admin no smoke, revista (23/12/2026, 04:08)

- **Questão**: a variável `GRAFANA_ADMIN_PASSWORD` deixava o alvo `smoke` dependente de alguém ler o segredo à mão.
- **Opções**: 1) manter a variável; 2) o script ler o segredo no Secrets Manager; 3) a consulta autenticada rodar dentro do container do Grafana, com a senha que o ECS já injetou nele.
- **Escolhida**: 3 (troca de abordagem; substitui a escolha de "Senha do admin no smoke"). **Por quê**: o alvo roda sozinho, o valor não sai do container e a consulta continua passando pelo listener HTTPS do ALB, pelo nome do Floci na rede. Perde: o smoke depende do nome que o Floci dá ao container.

### Achados do Sonar no smoke (23/12/2026, 04:58)

- **Questão**: a análise do PR #130 apontou quatro chamadas em texto claro (`shell:S5332`) e dois parâmetros sem nome (`shell:S7679`) no `smoke.sh`, e a nota de segurança caiu para B.
- **Opções**: 1) guardar os endereços em variável, o que cala a regra e não muda nada; 2) TLS no Collector e no Tempo: certificado e configuração nos dois lados numa pilha local; 3) ler o endereço OTLP no SSM e o Tempo só pelo Grafana, em HTTPS.
- **Escolhida**: 3. **Por quê**: o smoke passa a provar o contrato que os serviços vão usar, e a consulta ao Tempo segue o caminho de quem usa a pilha. Entre os containers o OTLP continua em HTTP, na rede interna do Floci, como registrado no ADR 0051. Fonte: análise do PR #130 e o smoke repetido no Floci, com saída 0.

### Prova do `apply` do zero (23/12/2026, 04:49)

- **Questão**: o primeiro `apply` tinha parado no meio, e o segundo completou o que faltava; faltava ver a pilha nascer de uma vez.
- **Resultado**: 26 recursos criados num só `apply` e smoke com saída 0 em 1 min 54 s ao todo. Os processos rodam sem root: Grafana com o uid 472, Collector e Tempo com o 10001 (`docker top`).
