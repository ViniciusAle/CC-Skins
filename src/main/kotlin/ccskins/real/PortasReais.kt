package ccskins.real

import ccskins.config.ConfigSkins
import ccskins.config.Skin
import ccskins.model.InfoPokemon
import ccskins.servico.PortasSkins
import com.cobblecrashers.core.api.CrashersCoreApi
import com.cobblemon.mod.common.Cobblemon
import com.cobblemon.mod.common.battles.BattleRegistry
import com.cobblemon.mod.common.pokemon.Pokemon
import net.minecraft.nbt.CompoundTag
import net.minecraft.server.MinecraftServer
import net.minecraft.server.level.ServerPlayer
import java.util.UUID
import java.util.concurrent.CompletableFuture

/** Adaptador Minecraft/Cobblemon do [PortasSkins]. Sem teste automatizado: vai ao servidor de teste. Tudo na thread do servidor. */
class PortasReais(private val server: MinecraftServer, private val config: () -> ConfigSkins) : PortasSkins {
    private fun jogador(uuid: UUID): ServerPlayer? = server.playerList.getPlayer(uuid)

    /** Acha o Pokemon do jogador na party ou no PC. */
    private fun achar(jogador: ServerPlayer, pokemon: UUID): Pokemon? =
        Cobblemon.storage.getParty(jogador).get(pokemon) ?: Cobblemon.storage.getPC(jogador).get(pokemon)

    private fun achar(pokemon: UUID): Pokemon? = server.playerList.players.firstNotNullOfOrNull { achar(it, pokemon) }

    override fun info(jogador: UUID, pokemon: UUID): InfoPokemon? {
        val p = jogador(jogador) ?: return null
        val pk = achar(p, pokemon) ?: return null
        return InfoPokemon(
            especie = pk.species.resourceIdentifier.path,
            dono = pk.getOwnerUUID(),
            noPartyOuPc = true,
            // Conservador: qualquer batalha do jogador bloqueia mexer em skin.
            emBatalha = BattleRegistry.getBattleByParticipatingPlayer(p) != null,
            // Pokemon anunciado no GTS sai da party/PC do vendedor, entao aqui nunca esta anunciado.
            anunciadoNoGts = false,
            aspectsForcados = pk.forcedAspects.toSet(),
        )
    }

    override fun aplicarAspect(pokemon: UUID, aspect: String): Boolean {
        val pk = achar(pokemon) ?: return false
        pk.forcedAspects = pk.forcedAspects + aspect
        return true
    }

    override fun removerAspect(pokemon: UUID, aspect: String): Boolean {
        val pk = achar(pokemon) ?: return false
        if (aspect !in pk.forcedAspects) return false
        pk.forcedAspects = pk.forcedAspects - aspect
        return true
    }

    override fun marcarSkin(pokemon: UUID, skin: Skin, uid: UUID) {
        val pk = achar(pokemon) ?: return
        // Convencao lida pelo ccgts (SkinTag): persistentData.cc_skin.nome = nome exibido.
        pk.persistentData.put("cc_skin", CompoundTag().apply { putString("id", skin.id); putString("uid", uid.toString()); putString("nome", skin.nome) })
    }

    override fun limparMarca(pokemon: UUID) { achar(pokemon)?.persistentData?.remove("cc_skin") }

    override fun tokensNoInventario(jogador: UUID): List<UUID> {
        val inv = jogador(jogador)?.inventory ?: return emptyList()
        return (0 until inv.containerSize).mapNotNull { i -> inv.getItem(i).takeIf { !it.isEmpty }?.let { TokenStack.ler(it)?.uid } }
    }

    override fun tirarToken(jogador: UUID, uid: UUID): Boolean {
        val p = jogador(jogador) ?: return false
        val inv = p.inventory
        for (i in 0 until inv.containerSize) {
            val st = inv.getItem(i)
            if (!st.isEmpty && TokenStack.ler(st)?.uid == uid) { st.shrink(1); inv.setChanged(); return true }
        }
        return false
    }

    override fun entregarToken(jogador: UUID, skin: Skin, uid: UUID, especie: String) {
        val p = jogador(jogador) ?: return
        val st = TokenStack.criar(skin, uid, config().itemBase, especie)
        if (!p.inventory.add(st)) p.drop(st, false)
    }

    override fun salvarAgora(jogador: UUID): CompletableFuture<Boolean> = CrashersCoreApi.salvarAgora(jogador)
}
