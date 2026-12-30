# GH-303: o `access` em container no ECS

Milestone `Access no ECS`. Fatos e fontes: [levantamento](./GH-303-levantamento.md). Decisões: [relatório](./GH-303-relatorio-de-decisoes.md). Efeitos: [análise imparcial](./GH-303-analise-imparcial.md).

## Objetivo

O `access` responde a permissão de cada comando dos outros serviços ([ADR 0033](../../docs/adr/0033-isolamento-por-workspace-e-autorizacao-nos-servicos.md)). Ele sai da Lambda, com partida fria, e passa a ficar sempre no ar no ECS, de uma a três instâncias, sem perder nenhum pedido na troca, na versão nova nem na parada de uma de duas instâncias. O `access-consumer`, que lê o stream da tabela, continua na Lambda.

## Desenho

```text
quem chama (fora da VPC)
  -> HTTP API do access (Terraform, endereço fixo no SSM)
       -> VPC Link -> balanceador interno, listener só do access -> 1 a 3 instâncias no ECS
       -> Lambda atual (só até o ECS se provar; escolhida por uma variável)
```

| Camada                          | O que entra                                                                                                                                                                  |
| ------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| L1, `infra-local-platform`      | Balanceador interno sem listener próprio, VPC Link, os grupos de segurança da cadeia (VPC Link, balanceador, serviços), o repositório `access` no ECR e os parâmetros no SSM |
| L4, `infra-local-access` (novo) | Serviço no ECS, listener, HTTP API com as rotas, permissões, escala, `access/api/base-url` e `access/api/id`                                                                 |
| Serviço                         | `Dockerfile`, alvos `docker:*`, medidas da JVM por instância; o `serverless.yml` deixa de publicar o endereço e publica `access/function/arn`                                |

- **Ordem de implantação**: plataforma, dados, `access` (Lambda), `infra-local-access`, e só então `process` e os demais.
- **Rotas**: só os prefixos de hoje (`/me`, `/people`, `/permissions`, `/platform-admins`, `/workspaces`); `/health` não fica exposto.
- **Porta 8081** no container: o Floci deixa no balanceador o IP da instância que caiu, e outro container na 8080 passaria por `access`.
- **HTTP no trecho interno só no Floci**, por variável, como em `envs/local/edge`; o padrão é HTTPS.

## Partes

### Pacote 1: o `access` no ECS, com a Lambda no ar

- [x] 1.1 #304: prova da entrada no Floci: API, VPC Link e balanceador interno; pedidos em sequência durante a parada de uma instância e durante uma versão nova. Critério: nenhum pedido perdido. Se falhar, a entrada volta ao mantenedor.
- [x] 1.2 #305: imagem do `access` e o repositório no ECR.
- [x] 1.3 #306: entrada privada na plataforma.
- [x] 1.4 #307: escala automática no módulo `service-ecs`, de 2 a 6 instâncias, por CPU a 60% (de 1 a 3, a 70%, desde a #331).
- [x] 1.5 #308: ambiente `infra-local-access`, com a troca entre ECS e Lambda por variável, e quem lê o endereço.
- [x] 1.6 #309: observabilidade (abaixo).
- [x] 1.7 #310: ADR 0066, ADRs 0004, 0008, 0009 e 0033, guias, runbook da troca e da volta, e scripts de teste.

### Ajustes antes de a Lambda sair

- [x] 1.8 #331: aquecer a instância antes de ela receber pedidos, comparar 0,5 com 1 CPU e passar o `access` e o BFF para 1 a 3 instâncias, com alvo de 70%.
- [x] 1.9 #332: repetir uma vez a leitura que o `access` não respondeu, nos cinco serviços Java e no BFF.

### Conferência no Floci, uma vez, com o pacote 1 na `main`

- [x] 2.1 Implantar com o código na `main`, trocar o endereço em quem consulta o `access` e conferir que cada serviço responde. A troca nos dois sentidos, a parada de uma instância e a versão nova foram provadas no pacote 1; por decisão do mantenedor (29/12/2026), não há medição nova.

### Pacote 2: a Lambda sai

- [x] 3.1 #311: remover a função, a API antiga, a integração com a Lambda e a variável da troca.

## Observabilidade

| Camada    | Já vem da base                                    | O que entra                                                               |
| --------- | ------------------------------------------------- | ------------------------------------------------------------------------- |
| Pedido    | Traces HTTP com `traceparent`, medidas por rota   | Conferir que o trace atravessa a API e o balanceador                      |
| Log       | JSON no stdout, com as medidas de negócio         | `/ecs/access` nas fontes do Collector                                     |
| Entrada   | Nada                                              | Log de acesso da HTTP API, com rota, status, duração e erro da integração |
| Instância | Nada: o Floci não publica CPU nem alvos saudáveis | Medidas da JVM por instância (OpenTelemetry), no painel `access`          |
| Alerta    | Nada                                              | Nenhuma instância do `access` no ar                                       |

## Volta atrás

| Passo                 | Como volta                                                                                                    | Tempo         |
| --------------------- | ------------------------------------------------------------------------------------------------------------- | ------------- |
| Troca para o ECS      | Aplicar `infra-local-access` com o destino `lambda`; o endereço não muda                                      | Uma aplicação |
| Versão nova da imagem | Aplicar a tag anterior. Na AWS, o ECS também desfaz sozinho a versão que não fica saudável; o Floci 2.7.0 não | Uma aplicação |
| Retirada da Lambda    | Reverter o pacote 2 e implantar de novo; só entra depois da conferência                                       | Um deploy     |

## Riscos

- **Endereço novo**: quem chama grava o endereço no deploy. A API antiga fica no ar até o último deles ser reimplantado.
- **Escala**: a métrica de CPU não existe no Floci. A prova usa uma métrica publicada pelo roteiro e mostra o mecanismo, não uma carga real.
- **Outra frente**: o serviço `assistance` (milestone 35) vai ler `access/api/base-url`. O nome não muda, mas a ordem de implantação sim; a outra sessão é avisada antes do merge.
- **Memória da máquina**: são mais dois containers Java de pé quando o ambiente local estiver no ar.
