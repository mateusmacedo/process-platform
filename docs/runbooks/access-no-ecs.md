# Runbook: access no ECS (versão nova e volta)

- **Responsável**: mantenedor da plataforma
- **Última revisão**: 2026-12-29
- **Ambiente**: `local`
- **Duração estimada**: 3 a 5 minutos para uma versão nova; 1 minuto para voltar à anterior

## Quando usar

- O alerta **Autorização sem instância no ar** disparou.
- Uma versão nova do `access` precisa entrar ou voltar.

## Impacto

O `access` responde a permissão de todos os serviços: sem ele, todo comando do painel falha. A versão nova não muda o endereço nem perde pedido. A escala vai de uma a três instâncias: com uma só no ar, a morte abrupta dela deixa a permissão fora até outra subir e aquecer ([ADR 0066](../adr/0066-access-no-ecs.md)).

## Pré-requisitos

- [ ] O Floci no ar, com `infra-local-platform` e `infra-local-data` aplicados.
- [ ] Os comandos rodam na raiz do checkout que guarda o state do Terraform, o principal.

## Passos

### Ver quantas instâncias atendem

```bash
pnpm nx run infra-local-access:smoke
```

Esperado: quatro linhas `ok`, com a quantidade de instâncias saudáveis.

### Subir uma versão nova (3 a 5 minutos, com a construção da imagem)

```bash
pnpm nx docker:run access
```

Esperado: a aplicação termina com as instâncias novas no lugar das antigas. As antigas só saem depois que as novas passam na saúde.

### Voltar à versão anterior (cerca de 1 minuto)

A tag da versão no ar aparece na saída do ambiente (`image_tag`), e as anteriores, no repositório `process-platform-access` do ECR.

```bash
TF_VAR_image_tag=<tag anterior> pnpm nx run infra-local-access:apply --excludeTaskDependencies
```

O `--excludeTaskDependencies` evita construir e publicar a imagem atual antes de voltar.

## Verificação

- `pnpm nx run infra-local-access:smoke` termina sem falha.
- No Grafana, o painel **Autorização** mostra 1 ou mais em **Instâncias no ar**, e o alerta volta ao normal em até 2 minutos.
- Depois de uma mudança na entrada ou no serviço, `pnpm nx run infra-local-access:prove` mostra zero pedidos perdidos.

## Rollback

Os dois passos são a volta um do outro: a versão nova e a anterior.

## Problemas conhecidos

| Sintoma                                                    | Causa provável                                                                 | O que fazer                                                                               |
| ---------------------------------------------------------- | ------------------------------------------------------------------------------ | ----------------------------------------------------------------------------------------- |
| O `plan` diz `Contrato SSM incompleto`                     | Falta a plataforma ou os dados                                                 | Rode o que a mensagem lista, na [ordem de implantação](../guides/ordem-de-implantacao.md) |
| `404` em toda rota pela API, com as instâncias saudáveis   | O Floci 2.7.0 repassou o estágio no caminho                                    | Confira `rewrite_request_path = true` no ambiente                                         |
| A aplicação falha com `circuit breaker detected a failure` | A imagem da etiqueta pedida não está no ECR; a versão anterior segue no ar     | Publique a imagem com `pnpm nx docker:push-floci access` ou volte à etiqueta anterior     |
| A tarefa nova cai antes de atender                         | A partida passou da carência da saúde (60 s), em geral com a máquina carregada | Veja o log em `/ecs/access` e aplique de novo com a máquina livre                         |
| O alerta dispara depois de remover o `access` de propósito | Ele vale para quem esteve no ar na última hora                                 | Some sozinho em até uma hora                                                              |

## Escalonamento

Abra uma issue com a saída do `smoke`, o horário e as últimas linhas do grupo de log `/ecs/access`.

## Histórico

| Data       | Quem       | O que mudou                                   |
| ---------- | ---------- | --------------------------------------------- |
| 2026-12-29 | mantenedor | Criação.                                      |
| 2026-12-29 | mantenedor | Saída da Lambda e da troca de destino (#311). |
