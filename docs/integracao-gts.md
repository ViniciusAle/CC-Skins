# Integração com o GTS (Parte 7)

Estado em 2026-12-21. Código lido: `CC GTS` (main, `50a6f1c`) e `CC Client` (`GtsModels.kt`). **Nada foi alterado nesses repos.**

## GTS Itens: o token passa sem mudança

- O GTS guarda o item com `ItemStack.save` (`SerialItem`, todos os componentes) e devolve com `ItemStack.parse`: `custom_data.cc_skin` (inclusive o `uid`), `custom_model_data`, nome e lore voltam idênticos. Não precisa de código.
- O `uid` não muda na venda. O comprador recebe o mesmo token e o banco do CCSkins decide se ele ainda vale (`UNUSED`/`RETURNED`). Token `APPLIED` ou `REVOKED` é inútil, mesmo vendido.
- **Limite do protocolo:** o ícone/tooltip do item usa o SNBT do stack, que o GTS corta em `GtsLimits.STACK = 1024` caracteres (acima disso manda só o id `minecraft:amethyst_shard`, sem textura nem lore). Um token com 2 linhas de lore curtas dá cerca de 520 caracteres (estimativa, não medido). Lore longa pode estourar: manter o lore do catálogo curto.
- **Risco conhecido:** um token "fantasma" (queda entre a reserva no banco e a retirada do item) fica `APPLIED` mas ainda no inventário; vendido no GTS seria um token morto. Mitigação a fazer: no login, tirar do inventário stacks cujo `uid` está `APPLIED` (ver pendências).

## GTS Pokémon: a tag da skin exige mudança de protocolo

O tooltip do Pokémon é montado pelo **ccclient** a partir de `GtsLinha` (campos fixos: nível, shiny, IVs, natureza, habilidade, golpes, bola, tera, amizade). Não há campo livre. O servidor (`ccgts`) enche a linha em `JogadorMinecraft.enriquecer`.

Mudança necessária (3 pontos, duas versões):

1. **ccclient:** `GtsLinha` ganha `val skin: String = ""` (nome exibido, até `GtsLimits.NAME`), o codec de rede escreve/lê o campo e o tooltip mostra uma linha "Skin: <nome>". Como o canal do ccclient usa a versão do mod, sobe a versão (0.21.0 -> 0.22.0) e o `ccgts` passa a exigir `[0.22,1)`.
2. **ccgts:** `enriquecer` preenche `skin`. A origem é `pokemon.forcedAspects` (aspect do catálogo, hoje `servindocomamor`) ou, mais fiel, `pokemon.persistentData.cc_skin` (marca que o CCSkins grava na aplicação: **ainda não grava**, precisa entrar no `PortasReais.aplicarAspect`). Um helper puro `SkinTag.de(aspects/dados): String` com teste.
3. **ccskins:** gravar `persistentData.cc_skin = {id, uid}` ao aplicar e apagar ao remover (hoje só mexe em `forcedAspects`).

Alternativa sem protocolo: traduzir o aspect no ccgts e reusar um campo existente (ex.: somar à lista `golpes`). Não recomendo: mistura dado com golpe e aparece errado na tela.

## Teste manual (servidor de teste, ainda não feito)

1. `/ccskins dar <você> sca_01` e conferir nome, lore e textura (CMD 2001) do token.
2. Vender no GTS Itens, comprar com outra conta: o token chega igual; `/ccskins auditoria token <uid>` mostra a emissão.
3. Aplicar (`/skin aplicar 1` com o token na mão) num Gligar/Gliscor e ver a skin com o craftmoba instalado; sem ele, o Pokémon aparece normal.
4. Sair e entrar: a skin continua (e o login reconcilia se faltar).
5. Anunciar o Pokémon com skin no GTS Pokémon e comprar: a skin sobrevive (o payload é `saveToNBT`).
6. `/skin remover 1`: o aspect some e o token volta.

## Pendências

- Decisão do dono: fazer a mudança de protocolo (ccclient 0.22 + ccgts 0.2)?
- ~~CCSkins: gravar `persistentData.cc_skin`; limpar do inventário, no login, tokens com `uid` `APPLIED`.~~ Feito (`limparFantasmas`, chamada no login; sem teste em jogo).
- Eco: venda direta de token e taxa de remoção (a taxa hoje é 0 por decisão); só quando o Eco for integrado.

## Implementado (aprovado pelo dono em 2026-12-21)

- `CC Client` branch `gts-skin-tag` (495ee97, worktree `CC Client-skin`): `GtsLinha.skin`, codec, tooltip "Skin: ...", versao 0.22.0; 219 testes OK; publicado no mavenLocal.
- `CC GTS` branch `skin-tag` (67512f6, worktree `CC GTS-skin`): `SkinTag` + `enriquecer` le `persistentData.cc_skin.nome`; versao 0.2.0, exige ccclient [0.22,1); 103 testes OK.
- `CC Skins` branch `parte-7-integracao` (044f483): grava/apaga `cc_skin {id, uid, nome}`; 72 testes OK.
- Nada em `main`, nada enviado ao remoto. Falta teste em jogo (cliente e servidor precisam ccclient 0.22 e ccgts 0.2).
