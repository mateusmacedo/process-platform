# GH-303: relatório de decisões

Plano: [GH-303-access-no-ecs.md](./GH-303-access-no-ecs.md).

## O que o mantenedor decidiu

### O `access` vira task do ECS (29/12/2026)

- **Questão**: o `access` responde a permissão de cada comando dos outros serviços, e na Lambda ele tem partida fria.
- **Escolhida**: passa para o ECS, depois da milestone "Painel em modo produção", com milestone e issues próprias.

### Escopo com os 9 elementos (29/12/2026)

- **Opções**: 1) os 9 elementos: imagem; serviço no ECS em ambiente Terraform próprio; entrada privada por API Gateway com VPC Link; endereço no SSM do Terraform; permissões próprias; duas instâncias com escala automática; observabilidade e alerta; troca sem queda, com a Lambda no ar até o ECS se provar; ADRs, guias e scripts; 2) os mesmos, sem a escala automática; 3) só imagem e ECS, sem trocar quem o chama.
- **Escolhida**: 1. O `access-consumer` continua na Lambda.
- **Fontes da lista**: `envs/local/services/services.auto.tfvars:59` (o ambiente `services` lê o endereço do `process`), `modules/alb/main.tf:17` (ALB público), `modules/service-ecs/variables.tf:127` (uma instância por padrão, sem escala automática) e `apps/backend/access/serverless.yml:63-88` (permissões de hoje).

### Entrada pelo balanceador interno (29/12/2026)

- **Questão**: o que fica entre o API Gateway (VPC Link) e os containers, porque o critério da entrega é não perder pedido na troca nem na parada de uma instância.
- **Opções**: 1) balanceador (ALB) interno: só a instância saudável recebe pedidos, e a parada espera os que estão em andamento; custa um recurso a mais na plataforma, com custo fixo na AWS real, e no Floci o trecho interno fica em HTTP; 2) Cloud Map direto: menos um recurso, sem espera na parada.
- **Escolhida**: 1.
- **Fonte**: [levantamento](./GH-303-levantamento.md), "A entrada privada".

## O que foi escolhido pelo caminho recomendado

### Milestone aberta com a 35 em andamento (29/12/2026)

- **Questão**: a rule `scope-confirmation` pede uma entrega por vez, e a milestone 35 está aberta na outra sessão.
- **Opções**: 1) abrir a 37 agora, como milestone de tema (sem número de entrega); 2) esperar a 35 fechar.
- **Escolhida**: 1.
- **Por quê**: o mantenedor pediu milestone e issues próprias para este trabalho depois da entrega anterior, já concluída, e as duas frentes não dividem arquivos de código. Ele é avisado na mensagem seguinte.

### O endereço do `access` fica fixo, e a troca é na integração (29/12/2026)

- **Questão**: a volta atrás aprovada era "apontar o SSM de novo para a Lambda", mas o endereço é gravado no deploy de 8 leitores (levantamento, "O endereço no SSM").
- **Opções**: 1) voltar pelo SSM e refazer 8 deploys; 2) a API do Terraform tem endereço fixo e escolhe entre o ECS e a Lambda pela integração da rota, por uma variável.
- **Escolhida**: 2.
- **Por quê**: a volta vira uma aplicação só, sem tocar em quem chama. Custa uma integração temporária com a Lambda, que sai junto com ela.

### Balanceador e VPC Link na plataforma, listener e API no ambiente do serviço (29/12/2026)

- **Opções**: 1) tudo no ambiente `access`: um lugar só, mas o próximo serviço privado criaria outro balanceador; 2) balanceador interno, VPC Link e grupos de segurança em L1, listener e API em L4; 3) um módulo novo para a entrada inteira.
- **Escolhida**: 2.
- **Por quê**: o ADR 0009 põe rede e balanceador em L1 e a regra do serviço em L4, e o módulo `alb` já existe. O custo é acrescentar a ele o modo interno.

### Um listener por serviço, com encaminhamento padrão (29/12/2026)

- **Opções**: 1) listener compartilhado, com regra por host; 2) listener próprio, sem regra.
- **Escolhida**: 2.
- **Por quê**: o Floci troca o `Host` pelo nome do balanceador nesse caminho (levantamento), e a regra por host nunca casaria.

### Porta 8081 no container (29/12/2026)

- **Opções**: 1) 8080 e um caminho de saúde próprio, como o BFF; 2) 8081, com o `/health` de sempre.
- **Escolhida**: 2.
- **Por quê**: o Floci deixa no balanceador o IP da instância que caiu (`envs/local/backoffice/main.tf:142-144`), e o caminho de saúde do Quarkus é fixado no build. A porta vem de `PORT`, que já é do contrato do ADR 0008.

### Dois recursos de serviço no módulo, com e sem escala (29/12/2026)

- **Questão**: a escala muda a quantidade de instâncias fora do Terraform, e a aplicação seguinte a desfaria.
- **Opções**: 1) ignorar a quantidade em todos os serviços do módulo: quebra a troca de modo do painel, que alterna entre 2 e 0; 2) um segundo recurso, só para o serviço com escala, que ignora a quantidade; 3) aceitar que cada aplicação volte ao mínimo.
- **Escolhida**: 2.
- **Por quê**: `ignore_changes` não aceita condição, e a 3 tiraria capacidade no meio de um pico. O custo é o bloco repetido no módulo.

### Escala por CPU, de 2 a 6 instâncias (29/12/2026)

- **Opções**: 1) CPU a 60%; 2) pedidos por instância, que exige um número medido em carga real.
- **Escolhida**: 1.
- **Por quê**: não há medição de carga para escolher o número da 2. O teto de 6 é um limite inicial, revisto quando houver medição.

### O alerta conta as instâncias pelas medidas da JVM (29/12/2026)

- **Questão**: o Floci não publica alvos saudáveis nem CPU, e o EventBridge dele não entrega em grupo de log (`EventBridgeInvoker.java:87-101`).
- **Opções**: 1) contar partidas e paradas no log: a escala para cima pareceria queda; 2) medidas da JVM por OpenTelemetry, que cada instância manda com o próprio identificador; 3) checagem HTTP do Collector no balanceador: mostra o serviço fora, e não uma instância.
- **Escolhida**: 2.
- **Por quê**: a extensão já está no serviço, o Collector já envia ao Prometheus, e as medidas trazem também a CPU e a memória que faltam no painel.

### Prova antes do código da entrada (29/12/2026)

- **Opções**: 1) escrever tudo e provar só na conferência final; 2) provar a entrada primeiro, com um roteiro pequeno.
- **Escolhida**: 2.
- **Por quê**: o resultado muda o desenho. Se perder pedido, o pacote inteiro muda.

### A prova usa o código real, e não recursos descartáveis (#304, 29/12/2026)

- **Questão**: um roteiro de prova criaria balanceador, API e serviço só para medir, e a remoção deles depende do mantenedor.
- **Opções**: 1) recursos descartáveis, removidos no fim; 2) escrever a entrada de verdade (#306, #305 e a parte da #308 que ela exige) e medir com ela, antes do resto.
- **Escolhida**: 2.
- **Por quê**: não deixa nada para limpar e mede o que vai ficar. Se a medida reprovar, o que se perde é o Terraform da entrada, ainda sem PR.

### Medidas da JVM só no build de container (#309, 29/12/2026)

- **Questão**: onde ligar as medidas por instância do `access`.
- **Opções**: 1) no `application.properties`, para os dois runtimes; a Lambda passaria a gravar eventos da JVM a cada partida; 2) no `build.gradle`, só com `-Pruntime=container`; 3) Micrometer, uma extensão nova.
- **Escolhida**: 2.
- **Por quê**: a Lambda não tem instância que dure e pagaria a partida mais lenta; a extensão já é dependência. A documentação do Quarkus marca as medidas por OpenTelemetry como prévia de tecnologia: por isso elas só alimentam painel e alerta, e nada do serviço depende delas.
- **Fonte**: `quarkus-opentelemetry` 3.40.1.2, modelo de configuração (`quarkus.otel.metrics.enabled` e `.exporter` são de build); guia de OpenTelemetry do Quarkus.

### As rotas da API privada saem do OpenAPI do `access` (#308, 29/12/2026)

- **Questão**: como listar as rotas sem abrir o que o serviço não publica.
- **Opções**: 1) prefixo com `{proxy+}`; abre método e caminho que não existem; 2) lista escrita no Terraform; segunda lista a manter; 3) lida do `openapi.yaml`, que o build do `access` grava e o git versiona.
- **Escolhida**: 3.
- **Por quê**: as 26 rotas de hoje são as mesmas do contrato, conferido por comparação; rota nova entra sozinha, e o `/health` fica de fora.

### Entrada privada como módulo próprio (#308, 29/12/2026)

- **Opções**: 1) recursos soltos no ambiente; sem teste; 2) módulo `private-http-api`, com testes de rota, de volta atrás, de criptografia e do registro de acesso.
- **Escolhida**: 2.
- **Por quê**: o ambiente que o usa nasce junto, como pede o `AGENTS.md` do Terraform, e a troca entre ECS e Lambda fica provada por teste.

### A API chama a Lambda por um papel, e não por permissão na função (#308, 29/12/2026)

- **Opções**: 1) `aws_lambda_permission`, gravada na função, que é do `serverless.yml`; 2) papel próprio com `lambda:InvokeFunction` só naquela função.
- **Escolhida**: 2.
- **Por quê**: mantém um dono por recurso (ADR 0004).

### A prova usa o state do checkout principal (#304, 29/12/2026)

- **Questão**: o state do Terraform local é um arquivo do checkout principal, e a prova roda antes do merge, por esta worktree.
- **Opções**: 1) provar só com o código na `main`; se reprovar, a entrada volta à decisão com o código já entregue; 2) copiar o state; o ambiente ficaria com dois; 3) aplicar daqui apontando para o arquivo do checkout principal, com cópia antes.
- **Escolhida**: 3.
- **Por quê**: o resultado decide o desenho, e o que se aplica é o que vai para a `main`. O Floci está reservado a esta sessão, e a outra foi avisada para não aplicar a plataforma até o merge.

### Padrão da troca é o container (#308, 29/12/2026)

- **Opções**: (a) `traffic_target` sem padrão, pedido a cada aplicação; (b) padrão `lambda` até a prova na `main`; (c) padrão `container`, com um alvo próprio para cada sentido.
- **Escolhida**: (c), com os alvos `traffic:lambda` e `traffic:container` no `infra-local-access`.
- **Por quê**: o estado declarado no código é o que se quer no ar; com (b), aplicar o ambiente devolveria o tráfego à Lambda sem ninguém pedir. O alvo próprio aplica só a entrada, não constrói imagem e levou 35 s em cada sentido (36 s para a Lambda, 35 s de volta, 26 rotas alteradas). Fonte: medição no Floci, 29/12/2026, 16:47.

### Porta 9401 do listener, drenagem de 30 s e carência de 60 s (#308, 29/12/2026)

- **Opções**: porta fixa por serviço numa faixa reservada, ou porta única com regra por host; drenagem e carência no padrão do módulo, ou ajustadas ao serviço.
- **Escolhida**: faixa 9400 a 9499, com a 9401 para o `access`; drenagem de 30 s; carência de 60 s.
- **Por quê**: o Floci troca o `Host` do pedido que vem da API, e a regra por host não casa. A drenagem cobre com folga o maior prazo de quem chama (5 s de leitura) e é igual ao `stopTimeout`. O Quarkus levou de 19 a 20 s para subir com 0,5 vCPU: com 30 s de carência, a máquina carregada derrubaria a tarefa nova. Fonte: log do serviço em `/ecs/access`.

### O endereço troca de dono com um intervalo sem o parâmetro (#308, 29/12/2026)

- **Opções**: (a) o `access` deixa de publicar os dois parâmetros, e o ambiente novo os cria em seguida; (b) importar os parâmetros para o state do Terraform antes do deploy; (c) nome novo de parâmetro, com os dois convivendo.
- **Escolhida**: (a).
- **Por quê**: (b) deixa dois donos no meio do caminho, e o deploy da Lambda apagaria o parâmetro já importado; (c) muda o contrato de sete consumidores. No intervalo, quem está no ar segue com o endereço que já leu, e um deploy de consumidor falha dizendo o parâmetro que falta.

### `moved` nos módulos que ganharam `count` (#306 e #307, 29/12/2026)

- **Opções**: recriar os recursos na primeira aplicação, ou declarar a mudança de endereço com blocos `moved`.
- **Escolhida**: blocos `moved` no `alb` e no `service-ecs`.
- **Por quê**: sem eles, o plano da plataforma destruiria o listener de redirecionamento do balanceador público. Com eles, o plano passou a 34 a criar e nenhum a destruir.

### Dois contornos do Floci na entrada (#308, 29/12/2026)

- **Opções**: esperar uma versão do emulador que não precise deles, ou contornar com variável que os desliga.
- **Escolhida**: contornar, com `listener_protocol = "http"` e `rewrite_request_path = true` só no ambiente local, marcados `WORKAROUND(floci-2.7.0)`.
- **Por quê**: o módulo nasce com o que vale na AWS (HTTPS com o nome conferido e sem reescrita), e o ambiente local desvia só onde o emulador obriga. Sem a reescrita, o serviço recebia `/$default/me` e respondia 404.

### Painéis do Grafana comprimidos na definição da tarefa (#309, 29/12/2026)

- **Opções**: (a) tirar painéis; (b) guardar os arquivos no S3 e baixá-los na partida; (c) comprimir com gzip dentro da definição.
- **Escolhida**: (c).
- **Por quê**: com os painéis novos, a definição chegou a 68.151 bytes, acima do limite de 64 KiB do ECS. (b) traz um bucket, uma permissão e uma falha nova na partida; (c) muda uma linha do comando e deixa folga.

### Lista fechada de medidas da JVM (#309, 29/12/2026)

- **Opções**: aceitar todas as `jvm.*`, ou só as usadas no painel e no alerta.
- **Escolhida**: `jvm.cpu.recent_utilization` e `jvm.memory.used`.
- **Por quê**: medida sem leitor só ocupa o Prometheus. A lista fica num lugar, o `filter/instance_metrics` do Collector, e acrescentar uma é uma linha.

### O smoke do `access` segue o cursor da busca (#310, 29/12/2026)

- **Opções**: limpar a tabela local, ou o roteiro seguir o cursor que a API devolve.
- **Escolhida**: seguir o cursor.
- **Por quê**: a busca lê no máximo 200 itens por pedido, e a tabela local tem 234. O defeito era do roteiro, que lia só a primeira página, e apareceria igual na Lambda.

### Checksums que faltavam na verificação de dependências (#305, 29/12/2026)

- **Opções**: desligar a verificação na construção da imagem, ou acrescentar os checksums.
- **Escolhida**: acrescentar os três que faltavam (`junit-bom` 5.13.3 e 5.9.2 e `opentelemetry-bom` 1.49.0).
- **Por quê**: a verificação protege contra dependência trocada. Os dois primeiros módulos foram conferidos com o Maven Central.

### A queda abrupta de uma instância fica como limite declarado (#304, 29/12/2026)

- **Opções**: (a) relatar o limite e levar a retentativa de quem chama ao mantenedor; (b) incluir a retentativa nesta entrega.
- **Escolhida**: (a).
- **Por quê**: a retentativa muda os seis serviços que consultam o `access`, fora dos 9 elementos confirmados. O balanceador cobre a parada e a versão nova sem perda; só a morte do processo sem aviso perde pedido, por cerca de 5 s.

### Aplicar de novo mantém quem está atendendo (#308, 29/12/2026)

- **Opções**: (a) manter o padrão `container` da entrada "Padrão da troca é o container" e avisar no runbook; (b) o ambiente registrar o destino no SSM e mantê-lo quando ninguém pede outro, como o `infra-local-backoffice` faz com a versão do painel.
- **Escolhida**: (b), que substitui aquela entrada. O parâmetro é o `access/api/traffic-target`, e só os alvos `traffic:lambda` e `traffic:container` o mudam.
- **Por quê**: com (a), depois da volta à Lambda, publicar a correção pelo `docker:run access` poria a versão ainda não conferida no ar. Achado da revisão do pacote. Provado no Floci: com a Lambda atendendo, a aplicação inteira não acusou mudança, e as 26 rotas continuaram nela.
- **Limite**: o Floci perde a descrição do parâmetro quando o valor muda, e a aplicação seguinte a repõe (uma mudança, sem efeito).

### O contrato espera a permissão da tarefa (#308, 29/12/2026)

- **Opções**: publicar o endereço com o serviço estável, ou com o serviço estável e a política da tarefa criada.
- **Escolhida**: a segunda.
- **Por quê**: a política é criada em paralelo com o serviço, e na primeira aplicação o endereço poderia sair antes de o `access` ler a tabela.

### O `access` entra no `local:provision` e no `local:destroy` (#310, 29/12/2026)

- **Opções**: deixar o ambiente fora dos dois, como a borda e a observabilidade, ou incluí-lo antes do `services` ao subir e depois dele ao destruir.
- **Escolhida**: incluir.
- **Por quê**: o `access` não é opcional, e o `run-worker` do `services` o consulta.

### A aplicação publica a imagem antes (#307, 29/12/2026)

- **Opções**: `apply` só com o `init`, ou dependendo do `docker:push-floci` do `access`, como no `services`.
- **Escolhida**: a segunda, e a volta de versão usa `--excludeTaskDependencies`.
- **Por quê**: a etiqueta da imagem muda com o conteúdo de `apps/backend`. Aplicado direto, sem a publicação, o Terraform pediu uma imagem que não existia, e a troca falhou no disjuntor do ECS, com a versão anterior no ar.

### O log de acesso da API privada fica sem leitor no ambiente local (#309, 29/12/2026)

- **Opções**: (a) incluir o grupo na lista do Collector; (b) documentar que ele fica vazio e onde o erro aparece.
- **Escolhida**: (b).
- **Por quê**: o Floci 2.7.0 aceita a configuração e não grava: nenhum evento depois de mais de 10 mil pedidos. O `502` e o `404` da API aparecem no log e no trace de quem chamou. Na AWS o grupo recebe as linhas.

### PR do pacote 1 pela #308, e a #303 aberta até o pacote 2 (29/12/2026)

- **Opções**: chave #303 no PR, que a fecharia, ou a chave de uma das partes.
- **Escolhida**: #308, a entrada privada, com a branch renomeada para `feat/GH-308-access-on-ecs` antes do primeiro envio.
- **Por quê**: a issue mãe só fecha com a retirada da Lambda (#311), e o `PR rules` pede a chave de uma issue que o PR fecha.

### Achados do Sonar no PR #312 (29/12/2026)

- **Questão**: cinco achados: três `shell:S7679` (parâmetro posicional sem variável local) no `lib.sh` e dois `docker:S8431` no `Dockerfile`.
- **Opções**: corrigir todos na causa, ou corrigir os de shell e aplicar aos dois de imagem a exceção do ADR 0015.
- **Escolhida**: a segunda, com o comentário que cita o ADR nos dois aceitos.
- **Por quê**: a imagem base fica por `tag@digest`, como manda a rule `security`; essa exceção é a que o mantenedor aprovou em 11/12/2026.

## Resultados da prova no Floci (29/12/2026)

| Situação                              | Pedidos    | Perdidos                                   | Tempo                                        |
| ------------------------------------- | ---------- | ------------------------------------------ | -------------------------------------------- |
| Parada de uma instância (`stop-task`) | 4.189      | 0                                          | 2 instâncias de volta em 15 s                |
| Versão nova (`force-new-deployment`)  | 4.875      | 0                                          | instâncias novas em 24 s                     |
| Queda abrupta (processo morto)        | 916        | 129 (123 com 502 e 6 sem resposta em 10 s) | cerca de 5 s, até o balanceador tirar o alvo |
| Volta para a Lambda                   | não medido | não medido                                 | 36 s, 26 rotas, mesmo endereço               |
| Retorno ao container                  | não medido | não medido                                 | 35 s                                         |

- Escala automática: com a CPU publicada em 95% (o Floci não a mede), o alarme disparou depois de 3 minutos, e o serviço foi de 2 para 4 e para 6 instâncias, o máximo.
- Aplicar de novo com a escala em 6 instâncias (carência de 30 para 60 s e definição nova da tarefa): a quantidade continuou em 6, em 62 s, com 246 pedidos e nenhum perdido; o plano seguinte não acusou mudança.
- Imagem ausente no ECR: a aplicação falhou pelo disjuntor do ECS, e as 6 instâncias da versão anterior continuaram no ar.
- Descida da escala: não medida, porque o alarme de CPU baixa pede 15 minutos seguidos.
- Alerta de instância fora: com uma instância só, ficou pendente em 2 min 33 s e disparou em 4 min 39 s.
- Smoke completo do `access` pela entrada nova: 116 de 116, o que prova as permissões no DynamoDB e no Cognito.
- Memória por instância: de 155 a 183 MiB, de 1 GiB.
- Primeiros pedidos depois da partida: a JVM fria segurou a fila por cerca de 3,4 s, com 0,5 vCPU.
