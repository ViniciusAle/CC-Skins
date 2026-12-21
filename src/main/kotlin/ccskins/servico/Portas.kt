package ccskins.servico

import ccskins.config.Skin
import ccskins.model.InfoPokemon
import java.util.UUID
import java.util.concurrent.CompletableFuture

/** O que o [ServicoSkin] precisa do mundo Minecraft/Cobblemon. Todas, menos `salvarAgora`, rodam na thread do servidor. */
interface PortasSkins {
    /** Fatos do Pokemon do jogador (party ou PC); null se nao existe ali. */
    fun info(jogador: UUID, pokemon: UUID): InfoPokemon?

    /** Soma o aspect aos `forcedAspects` do Pokemon. False se nao achou o Pokemon. */
    fun aplicarAspect(pokemon: UUID, aspect: String): Boolean

    /** Tira o aspect dos `forcedAspects`. False se nao havia. */
    fun removerAspect(pokemon: UUID, aspect: String): Boolean

    /** Tira UM stack do token com esse `uid` do inventario do jogador. False se nao estava la. */
    fun tirarToken(jogador: UUID, uid: UUID): Boolean

    /** Poe o token no inventario; sem espaco, solta aos pes do jogador (nunca perde). */
    fun entregarToken(jogador: UUID, skin: Skin, uid: UUID, especie: String)

    /** Grava o jogador agora no Core (confirmacao de persistencia); false/erro nao desfaz nada. */
    fun salvarAgora(jogador: UUID): CompletableFuture<Boolean>
}
