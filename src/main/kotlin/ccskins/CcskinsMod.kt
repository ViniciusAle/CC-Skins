package ccskins

import ccskins.config.CatalogoPadrao
import ccskins.config.ConfigSkins
import ccskins.config.LeitorConfig
import ccskins.config.Resultado
import ccskins.config.Skin
import com.cobblecrashers.core.api.CrashersCoreApi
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

    init {
        // O Core abre o banco no AboutToStart; usamos o Starting, como o GTS.
        NeoForge.EVENT_BUS.addListener<ServerStartingEvent> { iniciar() }
        NeoForge.EVENT_BUS.addListener<ServerStoppingEvent> { ligado = false }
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

    private fun iniciar() {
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
        ligado = true
        LOGGER.info("ccskins: ligado (instancia {}); regra {}, item base {}, {} skin(s) no catalogo.",
            CrashersCoreApi.serverId(), config.regra, config.itemBase, catalogo.size)
    }
}
