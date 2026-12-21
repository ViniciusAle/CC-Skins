# CC Skins (ccskins): spec de design

Status: **rascunho, aguardando aprovação do dono**. Nenhum código escrito. Base: `docs/requisitos_do_mod_cc_skins.md` (corrigido) e `docs/verificacao-cobblemon-1.8.4.md`.

## 1. Objetivo e escopo

Tokens de cosméticos para Pokémon (primeira coleção: "Servindo com Amor"). Mod **só de servidor** (`ccskins`, MC 1.21.1, NeoForge, Kotlin, Cobblemon 1.8.4), com visual por resource pack. Dependências: `crashescore` (obrigatório, banco e anti-dupe), `cobblemon` (obrigatório); `ccecon` e `ccgts` só como integração opcional/futura. Não registra item novo por skin (decisão do dono).

## 2. Formato do token

Item base `minecraft:amethyst_shard` (configurável; **nunca** um item que tenha entrada em `data/cobblemon/cosmetic_items`, p.ex. `paper`) com data components:

- `minecraft:custom_data`: `{cc_skin:{id:"sca_01", species:"pikachu", collection:"servindo_com_amor", uid:"<uuid>"}}`.
  - `id`, `species`, `collection`: como no requisito. `species` aceita um nome ou, no config, uma lista (skin para várias espécies/evoluções).
  - `uid`: UUID único por token emitido (acréscimo ao requisito): é a chave da trava anti-dupe (seção 6).
- `minecraft:custom_model_data`: **inteiro** único por skin (ex.: 2001...). **No 1.21.1 não existe o componente `item_model`** (só a partir do 1.21.2); o requisito foi corrigido. O resource pack liga o inteiro à textura via `overrides` com predicado `custom_model_data` no modelo do item base.
- `minecraft:item_name` e `minecraft:lore`: nome da skin, coleção, Pokémon compatível e instrução de uso. Textos vêm do config da skin, não do código.
- Tokens só são emitidos pelo mod (comando de admin `/ccskins dar`, loja/caixa/evento via API). Um stack de `cc_skin` sem `uid` registrado no banco é inválido.

Catálogo (config `config/ccskins/skins.json`): por skin, `id`, `colecao`, `especies`, `customModelData`, `aspect` (ex.: `ccskin_sca_01`), `nome`, `lore`. IDs/CMD do `.md` (`sca_01`, `2001`...) são provisórios até o dono preencher a tabela.

## 3. Validação (sempre no servidor)

Ao aplicar, nesta ordem, recusando na primeira falha com mensagem clara:

1. Token válido: base e componentes batem, `id` existe no catálogo, `customModelData` confere com o catálogo, `uid` presente e ainda `UNUSED` no banco.
2. Espécie compatível: `pokemon.species.resourceIdentifier` na lista da skin.
3. Dono legítimo: `pokemon.ownerUUID == jogador.uuid` e o Pokémon está na party/PC do jogador (nunca Pokémon selvagem ou de outro jogador); não está em batalha nem anunciado no GTS.
4. Pokémon sem skin da mesma coleção já aplicada (ou regra de troca, ver decisão (d)).
5. Banco disponível (`CrashersCoreApi.bancoDisponivel()`); senão recusa.

## 4. Aplicação do visual

`pokemon.forcedAspects = pokemon.forcedAspects + "ccskin_<id>"` (uma skin por coleção, removendo a anterior). Verificado: `setForcedAspects` recalcula aspects e o Cobblemon envia `AspectsUpdatePacket` ao cliente. Remover = tirar a string e reatribuir. Além do aspect, marca-se `persistentData.cc_skin = {id, uid}` como redundância para auditoria e para o tooltip do GTS (a confirmar a persistência, ver seção 8).

Cliente: precisa do **resource pack** com (a) os modelos de item dos tokens e (b) os resolvers/variações do Cobblemon que mapeiam `ccskin_<id>` para a textura/modelo. Sem o pack, o Pokémon aparece normal. O pack é distribuído pelos meios da rede (fora do escopo deste mod); o servidor pode oferecê-lo como resource pack do servidor (a decidir).

Fluxo do jogador (sem slot nativo; decisão técnica, ver verificação): segurar o token e clicar com o botão direito no próprio Pokémon fora da bola; alternativa por comando `/skin aplicar <slot da party>` com o token na mão. Menu (ccclient) é evolução futura. `COSMETIC_ITEM_PRE` é cancelado para stacks `cc_skin`, para o slot nativo nunca consumir o token.

**Achado importante (repo `pokelol`, mod `craftmoba`):** as skins da coleção já existem como aspect do Cobblemon, **`servindocomamor`**, com modelo/textura/resolver dentro do próprio mod craftmoba (não em resource pack separado); no MOBA a skin é aplicada por `aspect=servindocomamor` nas propriedades do Pokémon. Logo o `ccskins` deve forçar o aspect **existente** (`forcedAspects += "servindocomamor"`), não `ccskin_<id>`. O campo `aspect` do catálogo guarda isso; várias skins podem compartilhar o aspect (as 4 da coleção compartilham). O cliente precisa do mod/pack que traz o resolver (craftmoba ou o pack equivalente). Espécies: Sakura = Cherubi/Cherrim solar; Tox = Sneasel Hisui/Sneasler (+ Sneasel, Weavile); Gárgula = Gligar/Gliscor; Mandíbula = Mawile. Pendente: confirmar se aspect igual para espécies diferentes basta (o resolver decide por espécie) e como remover só a skin sem tocar outros aspects.

## 5. Opções de regra (decisão do dono)

- **DECIDIDO pelo dono em 2026-12-21: opção B (equipável/retornável).** A seguir, A fica só como referência.
- **DECIDIDO (d), 2026-12-21: remover a skin devolve o token de graça**, sem taxa (taxa via Eco fica como evolução futura, config `taxaRemocao=0`).
- **A, consumível**: ao aplicar, o token é gasto e a skin fica no Pokémon. Remover a skin não devolve o token (ou devolve, conforme decisão (d)). Anti-dupe simples: o `uid` do token é "queimado" no banco.
- **B, equipável/retornável**: o token fica preso ao Pokémon (guardado serializado no banco) e volta ao inventário na remoção. Exige estados `APPLIED/RETURNED` e transação atômica na devolução; mais risco e mais código. Pokémon com token preso passando por GTS/troca complica a posse.

O restante da spec vale para as duas; as diferenças estão marcadas no plano.

## 6. Persistência e trava anti-dupe (Crashers Core)

Toda SQL por `CrashersCoreApi.comBanco(SqlWork)` (assíncrono; resultado volta à thread do servidor com `server.execute`; nada de `.get()`). Tabelas (prefixo `ccskins_`, criadas no start):

- `ccskins_tokens(uid PK, skin_id, owner_uuid, status ENUM(UNUSED,APPLIED,RETURNED,REVOKED), created_at, updated_at, server_id)`: emissão registra `UNUSED`.
- `ccskins_applied(pokemon_uuid PK, skin_id, token_uid UNIQUE, owner_uuid, applied_at, server_id)`: estado atual de skin por Pokémon (para reaplicar o aspect se o save do Cobblemon perder, e para consulta de outros realms).
- `ccskins_audit(id, ts, server_id, actor_uuid, action, token_uid, pokemon_uuid, skin_id, detail)`: aplicar, remover, emitir, recusas (token repetido, espécie errada).

Aplicar (A): (1) valida; (2) `UPDATE ccskins_tokens SET status='APPLIED' WHERE uid=? AND status='UNUSED'` e confere linhas afetadas = 1 (token duplicado em outro realm perde aqui: o segundo recebe "token já usado"); (3) só então tira o item do inventário, grava `applied` e muda `forcedAspects`; (4) auditoria. Se a queda ocorrer entre (2) e (3), o token fica `APPLIED` sem skin: rotina de recuperação reaplica a partir de `ccskins_applied` ou marca para revisão; prefere perda auditada a dupe (mesma filosofia do GTS). Salvar o jogador logo depois com `CrashersCoreApi.salvarAgora(uuid)` (existe na API, usada pelo GTS; confirmar a assinatura no Core 0.3.2).

Dupe do próprio item (cópia de stack com mesmo `uid`): impedido pelo `UPDATE ... WHERE status='UNUSED'`; a cópia fica inútil.

## 7. Auditoria

Cada ação grava em `ccskins_audit` (quem, quando, realm, token, Pokémon, resultado). Comando de admin `/ccskins auditoria <jogador|uid>` e revogação `/ccskins revogar <uid>` (status `REVOKED`). Logs de erro de SQL no log do servidor.

## 8. Integração com GTS (e Eco, futuro)

- **GTS Itens**: o token é um `ItemStack` com componentes completos; o GTS já serializa com `ItemStack.save`, então nome/lore customizados e `custom_data` passam. Nenhum código no GTS é necessário para listar o token; a verificação é só manual. O `uid` continua válido (a posse não é registrada no token, só o uso). Item revogado vira inútil na aplicação.
- **GTS Pokémon**: o tooltip hoje vem de `ResumoPokemon`/linhas do ccclient (`CC GTS`). Mudança futura, em outra branch/repo: ler `pokemon.forcedAspects` (prefixo `ccskin_`) ou `persistentData.cc_skin` e acrescentar a tag "Skin: <nome>" às linhas. Isso exige uma API pública mínima do `ccskins` (`CcSkinsApi.skinDe(pokemon): SkinInfo?`) ou o GTS lê o aspect direto, sem depender do mod. Recomendo o segundo (acoplamento zero).
- **Eco (futuro)**: venda direta de token e taxa para remover skin, via API do `ccecon` com chave de idempotência (`ccskins:remover:<uid>`). Fora do escopo agora.

## 9. Configuração

`config/ccskins/ccskins.json`: item base, regra (A/B), taxa de remoção (0), se oferece resource pack. `config/ccskins/skins.json`: catálogo. Tudo validado na carga, com erros por campo.

## 10. Fora de escopo agora

Menu no ccclient, loja/caixa, taxa via Eco, tooltip no GTS, distribuição do resource pack, arte.

## 11. Riscos e perguntas abertas

Persistência de `forcedAspects` no `saveToNBT`/GTS (testar primeiro); comportamento do cliente sem resource pack; item base final; lista da coleção. Ver `docs/verificacao-cobblemon-1.8.4.md`.
