# Aplicar pelo slot cosmético nativo (shift + botão direito)

Estado em 2026-12-21. Análise estática do jar Cobblemon 1.8.4 (javap e arquivos de dados); nada rodado em jogo. Pedido do dono: (1) aplicar com shift+direito segurando o token, sem comando; (2) um token para toda a linha evolutiva, sem perder a skin ao evoluir; (3) sprites do token enviados em 4 PNGs.

## 1. O fluxo nativo existe e já faz o que o dono descreve

- Segurar um item e dar shift+direito no Pokémon abre a roda de interação do Cobblemon; com item aceito, aparece a opção de **slot cosmético** (`PokemonEntity.offerCosmeticItem`, `Pokemon.swapCosmeticItem`, `Pokemon.cosmeticItem`).
- O item **fica guardado no Pokémon** (`cosmeticItem: ItemStack`, com os componentes) e a ação de tirar devolve o item. Isso é a opção B (token retornável, de graça) quase de fábrica, e o `custom_data.cc_skin.uid` viaja junto.
- Quem decide o que o slot aceita são arquivos de dados `data/<namespace>/cosmetic_items/*.json`:
  `{"cosmeticItems":[{"aspects":["servindocomamor"],"consumedItem":"minecraft:amethyst_shard"}],"pokemon":["gligar","gliscor"]}`
  O campo `aspects` aceita texto livre, então pode ser o aspect `servindocomamor` que os resolvers do craftmoba já usam. Os mods do Cobblemon sincronizam essas regras com o cliente sozinhos (`CosmeticItemAssignmentSyncPacket`), então o mod continua só de servidor.
- O aspect é **calculado dinamicamente** a partir do item no slot e da espécie atual (`COSMETIC_SLOT_ASPECT` chama `findValidCosmeticForPokemonAndItem`). Não há `forcedAspects` a manter.

## 2. Evolução

Se a lista `pokemon` da regra tem a linha inteira, o aspect continua certo depois de evoluir e **o item nunca sai do slot**. Se uma espécie não está na lista, o item continua no Pokémon, só a skin some até voltar a uma espécie coberta. Nunca se perde o token. Preferência: gerar a lista pela cadeia de evolução do próprio Cobblemon (espécie + pré-evoluções + evoluções), em vez de lista escrita à mão.

## 3. O que muda no mod

- **Sai:** o comando `/skin`, a gravação de `forcedAspects`, a reserva no banco antes de mexer no mundo (o item agora é o estado) e a limpeza de fantasmas.
- **Entra:** um hook em `COSMETIC_ITEM_PRE` (evento cancelável, traz `pokemon`, `receiving` e `returning`) para validar o token (cc_skin completo, `uid` registrado e válido, espécie da linha) e cancelar o que não for nosso; e `COSMETIC_ITEM_POST` para auditar aplicado/removido e atualizar o banco (agora só log e antifraude, não mais a verdade).
- **Problema a tratar:** o Cobblemon só casa o **tipo do item** (não os componentes). Hoje as 4 skins usam `amethyst_shard` e têm espécies que não se cruzam, então cada espécie cai na regra certa. Mas um token da Sakura posto num Mawile seria aceito pela regra nativa; o hook em `COSMETIC_ITEM_PRE` precisa recusar. Quando duas coleções dividirem espécie, será preciso um item base diferente por coleção.
- **Regra de um slot só:** o Pokémon tem 1 slot cosmético, então 1 skin por vez (hoje a spec deixa 1 por coleção). Os cosméticos nativos do Cobblemon (óculos, etc.) usam o mesmo slot.
- **Regras (datapack):** o arquivo de regra precisa existir no jar/servidor. Se o catálogo `skins.json` continuar editável, as regras têm de ser geradas dele (ao iniciar) em vez de ficarem fixas no jar. Não verificado se uma regra de outro namespace (`ccskins`) é lida pelo Cobblemon.

## 4. As 4 imagens

Cada PNG tem 256x256 com uma grade de 8x8 células de 32x32 (64 desenhos parecidos: parecem variações sorteadas, não quadros de animação). Cores: rosa-cereja (Sakura), verde (Gárgula), roxo com chapéu (Mandíbula), branco/rosa (Tox), mas a correspondência é só pelo visual. Preciso saber **qual célula** (linha, coluna) usar de cada, ou se é para o resource pack do dono cortar. A textura do item é do resource pack (CMD 2001–2004), fora deste repo.

## Spike antes de reescrever

1. Regra `cosmetic_items` num namespace próprio é carregada? A opção aparece na roda ao segurar o token?
2. `COSMETIC_ITEM_PRE` dá para ler o `cc_skin` do `receiving`?
3. Skin visível e persistente ao sair/entrar, no PC e no GTS; sobrevive à evolução?

## Spike implementado (branch `spike-slot-cosmetico`, 2026-12-21)

Compila e passa nos 82 testes (7 novos do `ValidadorSlot`). **Nada rodou em jogo.** O comando `/skin` continua funcionando; o slot nativo convive com ele.

- `src/main/resources/data/ccskins/cosmetic_items/*.json`: uma regra por skin (item `amethyst_shard`, aspect `servindocomamor`, linha evolutiva inteira).
- `real/SlotCosmetico.kt`: hook em `COSMETIC_ITEM_PRE` (cancela se o item for da base mas nao for token valido para a especie; tirar o item e sempre permitido) e `COSMETIC_ITEM_POST` (so log do uid que entrou/saiu).
- `servico/ValidadorSlot.kt` (puro, testado): token integro, no catalogo, com uid e da especie certa.
- **Ainda nao faz:** consultar o banco (o evento e sincrono: token falsificado com `cc_skin` valido e uid inventado passa), atualizar o status no banco, auditar, gravar `persistentData.cc_skin` para a tag do GTS.

### Resource pack animado

`tools/gerar_pack.py` (precisa do Pillow) le `resourcepack/fonte/grade_N.png` (8x8 de 32x32) e gera `resourcepack/ccskins-pack`: tira 32x2048 por skin, `.png.mcmeta` com `frametime` 2, modelos e o override de `amethyst_shard` por `custom_model_data`. A correspondencia grade -> skin e **palpite pelas cores** (tabela `SKINS` no script).
O pack nao vai para a Craftmoba: o teste e no servidor de teste (CC Server) e na instancia Prism CC TESTE (ver abaixo).

### Onde colocar os mods de teste

Servidor de teste: `Documents\GitHub\CC MODS\CC Server\mods`. Instancia Prism **CC TESTE** (`%APPDATA%\PrismLauncher\instances\CC TESTE\minecraft`): **so o mod client** (ccclient) e o resource pack.

| Onde | O que | De onde vem | Observacao |
|---|---|---|---|
| CC Server\mods | `ccskins-0.1.0.jar` | `CC Skins\build\libs` (branch `spike-slot-cosmetico`) | novo |
| CC Server\mods | `ccgts-0.2.0.jar` | `CC GTS-skin\build\libs` (branch `skin-tag`) | substitui `ccgts-0.1.0.jar` |
| CC Server\mods | `ccclient-0.22.0.jar` | `CC Client-skin\build\libs` (branch `gts-skin-tag`) | substitui `ccclient-0.21.0.jar` |
| CC TESTE\minecraft\mods | `ccclient-0.22.0.jar` | idem | substitui `ccclient-0.21.0.jar`; nenhum outro mod CC aqui |
| CC TESTE\minecraft\resourcepacks | `ccskins-pack.zip` | zip de `CC Skins\resourcepack\ccskins-pack` (conteudo na raiz do zip) | icone do token (estatico); ativar nas opcoes do jogo |
| CC TESTE\minecraft\resourcepacks | `ccskins-pokemon.zip` | assets `servindocomamor` extraidos do `cobblecrashers-0.141.0.jar` da Craftmoba (40 arquivos) | modelo, textura, animacao, poser e resolver da skin do Pokemon; ativar tambem |

O servidor ja tem `cccore-0.3.2` (o ccskins exige `[0.3.2,1)`) e o Cobblemon 1.8.4. O banco MySQL do Core precisa estar de pe, senao o `/skin` recusa com "servico indisponivel" (o slot nativo nao usa o banco). O EULA do Minecraft e do usuario: nao aceitar por ele.

### Roteiro do teste em jogo

1. Subir o CC Server com os 3 jars acima; entrar pela instancia CC TESTE com o pack ativo. `/ccskins dar <voce> sca_01`: o token anima? (se nao, o `custom_model_data` do pack nao casou).
2. Segurar o token e shift + botao direito num Gligar: a roda mostra a opcao de slot cosmetico? Aplicar: a skin aparece? (a skin so se ve com as texturas/resolvers das skins no cliente; sem elas o Pokemon fica normal).
3. Mesmo token num Pikachu e num Mawile: a roda nem oferece, ou o hook recusa com mensagem?
4. Evoluir o Gligar para Gliscor: a skin continua e o token continua no slot?
5. Sair e entrar, mandar para o PC e anunciar no GTS: o item e a skin permanecem? O tooltip do GTS mostra "Skin: ..."? (essa tag le `persistentData.cc_skin`, que so o `/skin` grava; pelo slot nativo ela **nao aparece** ate ligarmos o POST).
6. Tirar o item do slot: o token volta ao inventario igual (mesmo uid)?
7. Log do servidor (`CC Server\logs\latest.log`): linhas `ccskins: slot cosmetico ...` com os uids.

### Onde ficam o modelo, a textura e a animacao da skin do Pokemon

No **cliente**, em assets do Cobblemon (`assets/cobblemon/bedrock/pokemon/{models,animations,posers,resolvers}` e `textures/pokemon`), hoje dentro do mod **cobblecrashers** da Craftmoba (`cobblecrashers-0.141.0.jar`). Nao estao no `ccclient` nem no `ccskins` (servidor). O servidor so diz ao cliente o aspect `servindocomamor`; sem esses assets o cliente nao tem o que desenhar e o Pokemon continua normal, mesmo com a skin aplicada no servidor. O `ccskins-pokemon.zip` e so uma copia desses 40 arquivos como resource pack para a CC TESTE.
**Cobertura:** o jar traz as 4 skins. Gligar, Gliscor, Mawile e Cherubi usam arquivos `*_servindocomamor`; Sneasel, Weavile, Sneasler e Cherrim solar usam arquivos com sufixo `_cafe` cujos resolvers listam o aspect `servindocomamor` (por isso o filtro so por nome deixou essas espécies de fora na primeira versao do pack). O `ccskins-pokemon.zip` (CC TESTE) inclui as 8 especies (cerca de 150 arquivos).
