# Conferência da etapa 1 no Floci (#256, #257 e #258)

Feita em 28/12/2026, no painel do Floci em `https://localhost:3000`, com o Terraform aplicado a partir do checkout principal. As horas são de Brasília, salvo onde está `Z`.

## Resultado por critério

| Issue | Critério                                                    | Resultado                                                                                                                            |
| ----- | ----------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------ |
| #256  | A jornada inteira passa pelo painel compilado               | Passou: entrada, quadro, execução, tarefa, anexo com envio e download do mesmo arquivo, editor, oito telas, gestão de acesso e saída |
| #256  | O tempo real passa de 60 s pelo balanceador                 | Passou: canal aberto por 135 s, 9 batimentos, maior silêncio de 15 s, aviso entre 0,5 s e 1,9 s                                      |
| #256  | Quem chega sem sessão vai para `/entrar`                    | Passou                                                                                                                               |
| #256  | A troca de modo é um comando e não apaga dado               | Passou: desenvolvimento para produção às 17:22, com os dados mantidos                                                                |
| #256  | Os logs do painel chegam ao Loki                            | Passou: `service_name="backoffice"`                                                                                                  |
| #256  | O tempo de carga dos dois modos está medido                 | Medido, na tabela abaixo                                                                                                             |
| #257  | Nenhum pedido falha durante a troca de versão               | Passou na segunda troca, com o `access` já aquecido: 6.765 respostas, todas 200                                                      |
| #257  | A aba aberta na versão antiga se atualiza sozinha           | Passou: 1 recarga, na navegação seguinte, sem falha                                                                                  |
| #257  | A volta é um comando, com o tempo medido                    | Passou: 138 s do comando ao fim                                                                                                      |
| #257  | O log mostra qual versão atendeu                            | Passou: campo `version`                                                                                                              |
| #258  | O erro provocado aparece uma vez no Loki, com o `requestId` | Passou                                                                                                                               |
| #258  | O alerta dispara                                            | Passou, conferido pelas medidas e pelo log do Grafana                                                                                |
| #258  | Os cabeçalhos saem nas telas e nos arquivos estáticos       | Passou, também no redirecionamento                                                                                                   |

## Troca de versão sob navegação contínua

Quatro navegadores abriam telas sem parar, cada tela com três arquivos estáticos e uma consulta de sessão.

| Troca                                         | Duração                  | Telas            | Estáticos        | Sessão                   |
| --------------------------------------------- | ------------------------ | ---------------- | ---------------- | ------------------------ |
| `sha-a331dff` para `sha-61ccdc4`, às 19:15:31 | 67 s, só o `apply`       | 946, todas 200   | 2.838, todos 200 | 928 com 200 e 18 com 502 |
| Volta para `sha-a331dff`, às 19:20:06         | 138 s, do comando ao fim | 1.353, todas 200 | 4.059, todos 200 | 1.353, todas 200         |

Os 18 erros da primeira troca começaram antes do `apply` e não vêm do painel. O log do `backoffice-bff` mostra a consulta de autorização recusada: 13 vezes o `access` respondeu 500 em `/me`, e as outras passaram do prazo de espera. Era a partida a frio do `access` com quatro navegadores simultâneos. Com ele aquecido, a mesma navegação passou inteira.

Na volta, a versão antiga atendeu até 22:21:57Z e a nova desde 22:21:57Z. A resposta mais lenta levou 2,6 s.

A aba aberta às 19:19:50 em `sha-61ccdc4` seguiu nela enquanto ficou parada. Às 19:22:10, a navegação seguinte a levou para `sha-a331dff`, com uma recarga e nenhuma falha.

## Tempo de carga dos dois modos

Mediana de 5 rodadas por tela, em milissegundos, com quatro medidas: resposta do servidor, primeiro conteúdo, carga completa e quilobytes de arquivos do Next.

Com o cache do navegador vazio:

| Tela                     | Compilado: resposta, conteúdo, carga, KB | Desenvolvimento: resposta, conteúdo, carga, KB |
| ------------------------ | ---------------------------------------- | ---------------------------------------------- |
| `/quadro`                | 132, 936, 1.801, 376                     | 345, 604, 1.441, 1.331                         |
| `/processos`             | 24, 392, 1.289, 558                      | 195, 528, 1.927, 1.724                         |
| `/processos/execucao`    | 39, 392, 949, 447                        | 341, 776, 1.715, 1.407                         |
| `/processos/tarefas`     | 29, 404, 840, 290                        | 210, 412, 1.309, 1.104                         |
| `/administracao/espacos` | 25, 320, 690, 251                        | 269, 464, 1.252, 1.021                         |

Com o cache cheio:

| Tela                     | Compilado: resposta, conteúdo, carga | Desenvolvimento: resposta, conteúdo, carga |
| ------------------------ | ------------------------------------ | ------------------------------------------ |
| `/quadro`                | 36, 280, 299                         | 267, 684, 978                              |
| `/processos`             | 28, 216, 288                         | 202, 964, 1.471                            |
| `/processos/execucao`    | 34, 140, 199                         | 262, 520, 991                              |
| `/processos/tarefas`     | 22, 152, 165                         | 155, 288, 498                              |
| `/administracao/espacos` | 25, 96, 152                          | 195, 332, 522                              |

Com o cache cheio, o painel compilado carrega de 3 a 5 vezes mais rápido. Com o cache vazio, ele baixa de 3 a 4 vezes menos arquivos.

O `/quadro` compilado com o cache vazio ficou mais lento que o de desenvolvimento nesta rodada. Ele é a primeira tela medida, e numa rodada anterior, interrompida por uma falha de rede do navegador, deu 31, 296 e 1.096 ms. A carga da máquina passou de 7 durante as medições: os números servem para comparar os modos aqui, e não para prever o tempo na AWS.

## Erro do servidor, alerta e cabeçalhos

- O erro foi provocado com um cabeçalho `next-router-state-tree` inválido em `/perfil`, numa sessão real. A resposta foi 500, sem detalhe interno.
- O Loki recebeu uma linha, com `version`, `requestId`, `method`, `route` (`/perfil`, sem a consulta do endereço), `kind` e a pilha.
- O valor posto na consulta do endereço não aparece em nenhum log.
- A regra `erro-servidor-painel` disparou 1 min 46 s depois do erro: a medida dela deu 1, e o Grafana registrou o envio do alerta. A tela do Grafana não foi aberta, porque a senha é um segredo.
- `X-Content-Type-Options`, `Referrer-Policy`, `Permissions-Policy`, `Content-Security-Policy` e `X-Frame-Options` saem em `/entrar`, num arquivo estático e no redirecionamento de `/quadro`.
- `Strict-Transport-Security` sai para qualquer nome, menos `localhost`, como manda o `next.config.js`: a regra ficaria guardada no navegador e fecharia os outros endereços locais em HTTP.

## O que a conferência não cobre

- Uma troca de versão com o `access` frio: nela, a consulta de sessão pode falhar por causa da Lambda. A mudança do `access` para o ECS está decidida para depois desta entrega.
- O tempo de carga em rede real e com o HTTPS da AWS.
