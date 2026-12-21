package ccskins

import ccskins.command.ComandoSkin
import ccskins.config.CatalogoPadrao
import ccskins.config.ConfigSkins
import ccskins.config.LeitorConfig
import ccskins.config.Resultado
import ccskins.config.Skin
import ccskins.real.PortasReais
import ccskins.repo.RepositorioMySql
import ccskins.servico.ServicoSkin
import com.cobblecrashers.core.api.CrashersCoreApi
import com.cobblemon.mod.common.Cobblemon
import net.minecraft.server.MinecraftServer
import net.minecraft.server.level.ServerPlayer
import net.neoforged.neoforge.event.RegisterCommandsEvent
import net.neoforged.neoforge.event.entity.player.PlayerEvent
import net.neoforged.fml.ModList
import net.neoforged.fml.common.Mod
import net.neoforged.fml.loading.FMLPaths
import net.neoforged.neoforge.common.NeoForge
import net.neoforged.neoforge.event.server.ServerStartingEvent
import net.neoforged.neoforge.event.server.ServerStoppingEvent
import org.apache.logging.log4j.LogManager
import java.nio.file.Files
import java.nio.file.Path

/** CCSkins: tokens de skins para Pokemon. So servidor. Parte 1: base, config e catalogo (sem logica de skin ainda). */
@Mod(CcskinsMod.ID)
class CcskinsMod {
    companion object {
        const val ID = "ccskins"
        val LOGGER = LogManager.getLogger(ID)
    }

    @Volatile private var config: ConfigSkins = ConfigSkins()
    @Volatile private var catalogo: List<Skin> = emptyList()
    @Volatile private var ligado = false
    @Volatile private var servico: ServicoSkin? = null

    init {
        // O Core abre o banco no AboutToStart; usamos o Starting, como o GTS.
        NeoForge.EVENT_BUS.addListener<RegisterCommandsEvent> { ComandoSkin { servico }.registrar(it.dispatcher) }
        NeoForge.EVENT_BUS.addListener<ServerStartingEvent> { iniciar(it.server) }
        NeoForge.EVENT_BUS.addListener<ServerStoppingEvent> { ligado = false; servico = null }
        // Queda no meio de uma aplicacao: o banco e a verdade, entao poe de volta o aspect que faltou.
        NeoForge.EVENT_BUS.addListener<PlayerEvent.PlayerLoggedInEvent> { ev ->
            val p = ev.entity as? ServerPlayer ?: return@addListener
            val s = servico ?: return@addListener
            Cobblemon.storage.getParty(p).forEach { s.reconciliar(p.uuid, it.uuid) }
        }
    }

    private fun pasta(): Path = FMLPaths.CONFIGDIR.get().resolve("ccskins")

    /** Le os dois arquivos; erro mantem o que estava valendo. */
    private fun carregarConfig() {
        val dir = pasta()
        Files.createDirectories(dir)
        val arqConfig = dir.resolve("ccskins.json"); val arqSkins = dir.resolve("skins.json")
        if (!Files.exists(arqConfig)) Files.writeString(arqConfig, "{}\n")
        if (!Files.exists(arqSkins)) Files.writeString(arqSkins, CatalogoPadrao.JSON)
        when (val r = LeitorConfig.lerConfig(Files.readString(arqConfig))) {
            is Resultado.Ok -> config = r.valor
            is Resultado.Falha -> LOGGER.error("config/ccskins/ccskins.json invalido; mantendo a configuracao anterior: {}", r.erros.joinToString("; "))
        }
        when (val r = LeitorConfig.lerCatalogo(Files.readString(arqSkins))) {
            is Resultado.Ok -> catalogo = r.valor
            is Resultado.Falha -> LOGGER.error("config/ccskins/skins.json invalido; mantendo o catalogo anterior: {}", r.erros.joinToString("; "))
        }
    }

    private fun iniciar(server: MinecraftServer) {
        carregarConfig()
        // O toml marca as dependencias como SERVER; num mundo de jogador o FML nao as exige, entao conferimos antes de tocar no Core.
        val faltando = listOf("crashescore", "cobblemon").filterNot { ModList.get().isLoaded(it) }
        if (faltando.isNotEmpty()) {
            LOGGER.error("CCSkins desligado: faltam os mods {}.", faltando)
            return
        }
        if (!CrashersCoreApi.bancoDisponivel()) {
            LOGGER.error("CCSkins desligado: o banco do CrashersCore esta indisponivel.")
            return
        }
        val repo = RepositorioMySql()
        val serverId = CrashersCoreApi.serverId()
        repo.criarEsquema().thenAccept {
            servico = ServicoSkin(repo, PortasReais(server) { config }, { catalogo }, { config }, serverId, { CrashersCoreApi.bancoDisponivel() },
                { server.execute(it) }, { LOGGER.warn(it) })
            ligado = true
            LOGGER.info("ccskins: ligado (instancia {}); regra {}, item base {}, {} skin(s) no catalogo.", serverId, config.regra, config.itemBase, catalogo.size)
        }.exceptionally { LOGGER.error("CCSkins desligado: nao foi possivel preparar o banco: {}", it.message); null }
    }
}
