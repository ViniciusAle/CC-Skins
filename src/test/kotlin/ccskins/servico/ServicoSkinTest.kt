package ccskins.servico

import ccskins.config.ConfigSkins
import ccskins.config.Skin
import ccskins.model.AcaoAuditoria
import ccskins.model.DadosToken
import ccskins.model.InfoPokemon
import ccskins.model.SkinAplicada
import ccskins.model.StatusToken
import ccskins.repo.RepositorioFalso
import ccskins.repo.RepositorioSkins
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CompletableFuture.completedFuture

class ServicoSkinTest {
    private val jogador = UUID.randomUUID()
    private val pokemon = UUID.randomUUID()
    private val srv = "survival-1"
    private val gargula = Skin("sca_01", "servindo_com_amor", setOf("gligar", "gliscor"), 2001, "servindocomamor", "Gargula Amor")
    private val gemea = Skin("sca_09", "outra_colecao", setOf("gligar"), 2009, "servindocomamor", "Gemea")
    private val catalogo = listOf(gargula, gemea)

    private class PortasFalsas(val jogador: UUID, val pokemon: UUID) : PortasSkins {
        var info: InfoPokemon? = InfoPokemon("gligar", jogador, noPartyOuPc = true, emBatalha = false, anunciadoNoGts = false, aspectsForcados = emptySet())
        val aspects = mutableSetOf<String>()
        val inventario = mutableListOf<UUID>()
        val entregues = mutableListOf<UUID>()
        var salvou = 0
        var aspectFalha = false
        var marca: String? = null
        override fun info(jogador: UUID, pokemon: UUID) = info?.copy(aspectsForcados = aspects.toSet())
        override fun aplicarAspect(pokemon: UUID, aspect: String): Boolean { if (aspectFalha) return false; aspects += aspect; return true }
        override fun removerAspect(pokemon: UUID, aspect: String): Boolean = aspects.remove(aspect)
        override fun marcarSkin(pokemon: UUID, skin: Skin, uid: UUID) { marca = skin.nome }
        override fun limparMarca(pokemon: UUID) { marca = null }
        override fun tokensNoInventario(jogador: UUID): List<UUID> = inventario.toList()
        override fun tirarToken(jogador: UUID, uid: UUID) = inventario.remove(uid)
        override fun entregarToken(jogador: UUID, skin: Skin, uid: UUID, especie: String) { entregues += uid }
        override fun salvarAgora(jogador: UUID): CompletableFuture<Boolean> { salvou++; return completedFuture(true) }
    }

    private val portas = PortasFalsas(jogador, pokemon)
    private var bancoOk = true
    private fun servico(repo: RepositorioSkins) = ServicoSkin(repo, portas, { catalogo }, { ConfigSkins() }, srv, { bancoOk }, { it.run() }, { })

    private fun novoToken(repo: RepositorioSkins, skin: Skin = gargula): Pair<UUID, DadosToken> {
        val uid = UUID.randomUUID()
        repo.emitirToken(uid, skin.id, jogador, srv, null).get()
        portas.inventario += uid
        return uid to DadosToken(skin.id, "gligar", skin.colecao, uid, skin.customModelData)
    }

    @Test fun aplicar_ok_reserva_no_banco_tira_o_token_poe_o_aspect_e_salva() {
        val repo = RepositorioFalso(); val s = servico(repo); val (uid, dados) = novoToken(repo)
        val r = s.aplicar(jogador, pokemon, dados).get()
        assertEquals(ResultadoAcao.Ok(gargula), r)
        assertEquals(StatusToken.APPLIED, repo.statusDoToken(uid).get())
        assertEquals(setOf("servindocomamor"), portas.aspects)
        assertTrue(portas.inventario.isEmpty())
        assertEquals(1, portas.salvou)
    }

    @Test fun aplicar_recusado_nao_muda_nada_e_e_auditado() {
        val repo = RepositorioFalso(); val s = servico(repo); val (uid, dados) = novoToken(repo)
        portas.info = portas.info!!.copy(especie = "pikachu")
        assertEquals(ResultadoAcao.Recusado(Recusa.ESPECIE_INCOMPATIVEL), s.aplicar(jogador, pokemon, dados).get())
        assertEquals(StatusToken.UNUSED, repo.statusDoToken(uid).get())
        assertTrue(portas.aspects.isEmpty()); assertEquals(listOf(uid), portas.inventario)
        assertEquals(AcaoAuditoria.RECUSADO, repo.auditoria(uid, null, 1).get().single().acao)
    }

    @Test fun banco_indisponivel_recusa_sem_chamar_o_repositorio() {
        val repo = RepositorioFalso(); val s = servico(repo); val (uid, dados) = novoToken(repo)
        bancoOk = false
        assertEquals(ResultadoAcao.Recusado(Recusa.BANCO_INDISPONIVEL), s.aplicar(jogador, pokemon, dados).get())
        assertEquals(StatusToken.UNUSED, repo.statusDoToken(uid).get())
    }

    @Test fun token_ja_usado_em_outro_Pokemon_e_recusado() {
        val repo = RepositorioFalso(); val s = servico(repo); val (_, dados) = novoToken(repo)
        s.aplicar(jogador, pokemon, dados).get()
        portas.inventario += dados.uid!!   // copia do mesmo token (tentativa de dupe)
        portas.aspects.clear()
        assertEquals(ResultadoAcao.Recusado(Recusa.TOKEN_JA_USADO), s.aplicar(jogador, UUID.randomUUID(), dados).get())
        assertTrue(portas.aspects.isEmpty())
    }

    @Test fun corrida_o_banco_recusa_a_reserva_depois_da_validacao() {
        val real = RepositorioFalso()
        val repo = object : RepositorioSkins by real {
            override fun aplicar(aplicada: SkinAplicada): CompletableFuture<Boolean> = completedFuture(false)
        }
        val (_, dados) = novoToken(real)
        assertEquals(ResultadoAcao.Recusado(Recusa.TOKEN_JA_USADO), servico(repo).aplicar(jogador, pokemon, dados).get())
        assertTrue(portas.aspects.isEmpty())
    }

    @Test fun token_que_sumiu_do_inventario_desfaz_a_reserva() {
        val repo = RepositorioFalso(); val s = servico(repo); val (uid, dados) = novoToken(repo)
        portas.inventario.clear()
        assertEquals(ResultadoAcao.Recusado(Recusa.ITEM_SUMIU), s.aplicar(jogador, pokemon, dados).get())
        assertEquals(StatusToken.RETURNED, repo.statusDoToken(uid).get())
        assertTrue(repo.skinsDoPokemon(pokemon).get().isEmpty()); assertTrue(portas.aspects.isEmpty())
    }

    @Test fun Pokemon_entra_em_batalha_durante_a_reserva_desfaz() {
        val real = RepositorioFalso()
        val repo = object : RepositorioSkins by real {
            override fun aplicar(aplicada: SkinAplicada): CompletableFuture<Boolean> {
                portas.info = portas.info!!.copy(emBatalha = true)
                return real.aplicar(aplicada)
            }
        }
        val (uid, dados) = novoToken(real)
        assertEquals(ResultadoAcao.Recusado(Recusa.EM_BATALHA), servico(repo).aplicar(jogador, pokemon, dados).get())
        assertEquals(StatusToken.RETURNED, real.statusDoToken(uid).get())
        assertEquals(listOf(uid), portas.inventario)   // o item nunca saiu
    }

    @Test fun aspect_que_falha_devolve_a_reserva_e_o_token() {
        val repo = RepositorioFalso(); val s = servico(repo); val (uid, dados) = novoToken(repo)
        portas.aspectFalha = true
        assertEquals(ResultadoAcao.Recusado(Recusa.ERRO_INTERNO), s.aplicar(jogador, pokemon, dados).get())
        assertEquals(StatusToken.RETURNED, repo.statusDoToken(uid).get())
        assertEquals(listOf(uid), portas.entregues)
    }

    @Test fun erro_no_banco_vira_ERRO_INTERNO_sem_mudar_o_Pokemon() {
        val real = RepositorioFalso()
        val repo = object : RepositorioSkins by real {
            override fun statusDoToken(uid: UUID): CompletableFuture<StatusToken?> = CompletableFuture.failedFuture(RuntimeException("banco caiu"))
        }
        val (_, dados) = novoToken(real)
        assertEquals(ResultadoAcao.Recusado(Recusa.ERRO_INTERNO), servico(repo).aplicar(jogador, pokemon, dados).get())
        assertTrue(portas.aspects.isEmpty())
    }

    @Test fun remover_tira_o_aspect_devolve_o_token_e_salva() {
        val repo = RepositorioFalso(); val s = servico(repo); val (uid, dados) = novoToken(repo)
        s.aplicar(jogador, pokemon, dados).get(); portas.salvou = 0
        assertEquals(ResultadoAcao.Ok(gargula), s.remover(jogador, pokemon, null).get())
        assertEquals(StatusToken.RETURNED, repo.statusDoToken(uid).get())
        assertTrue(portas.aspects.isEmpty()); assertEquals(listOf(uid), portas.entregues); assertEquals(1, portas.salvou)
    }

    @Test fun aplicar_grava_a_marca_com_o_nome_e_remover_apaga() {
        val repo = RepositorioFalso(); val s = servico(repo); val (_, dados) = novoToken(repo)
        s.aplicar(jogador, pokemon, dados).get()
        assertEquals("Gargula Amor", portas.marca)
        s.remover(jogador, pokemon, null).get()
        assertEquals(null, portas.marca)
    }

    @Test fun remover_uma_de_duas_skins_deixa_a_marca_da_que_sobrou() {
        val repo = RepositorioFalso(); val s = servico(repo)
        val (_, d1) = novoToken(repo); val (uid2, _) = novoToken(repo, gemea)
        s.aplicar(jogador, pokemon, d1).get()
        repo.aplicar(SkinAplicada(pokemon, gemea.colecao, gemea.id, uid2, jogador, srv)).get()
        s.remover(jogador, pokemon, gargula.colecao).get()
        assertEquals("Gemea", portas.marca)
    }

    @Test fun remover_sem_skin_recusa() {
        assertEquals(ResultadoAcao.Recusado(Recusa.SEM_SKIN), servico(RepositorioFalso()).remover(jogador, pokemon, null).get())
    }

    @Test fun remover_de_Pokemon_alheio_recusa() {
        val repo = RepositorioFalso(); val s = servico(repo); val (_, dados) = novoToken(repo)
        s.aplicar(jogador, pokemon, dados).get()
        portas.info = portas.info!!.copy(dono = UUID.randomUUID())
        assertEquals(ResultadoAcao.Recusado(Recusa.NAO_E_DONO), s.remover(jogador, pokemon, null).get())
    }

    @Test fun remover_mantem_o_aspect_se_outra_skin_aplicada_usa_o_mesmo() {
        val repo = RepositorioFalso(); val s = servico(repo)
        val (_, d1) = novoToken(repo); val (uid2, _) = novoToken(repo, gemea)
        s.aplicar(jogador, pokemon, d1).get()
        repo.aplicar(SkinAplicada(pokemon, gemea.colecao, gemea.id, uid2, jogador, srv)).get()   // 2a skin, outra colecao, mesmo aspect
        s.remover(jogador, pokemon, gargula.colecao).get()
        assertEquals(setOf("servindocomamor"), portas.aspects)
    }

    @Test fun limpar_fantasmas_tira_do_inventario_o_token_que_o_banco_ja_deu_como_aplicado() {
        val repo = RepositorioFalso(); val s = servico(repo); val (uid, _) = novoToken(repo)
        repo.aplicar(SkinAplicada(pokemon, gargula.colecao, gargula.id, uid, jogador, srv)).get()   // queda: aplicou no banco, item ficou
        assertEquals(1, s.limparFantasmas(jogador).get())
        assertTrue(portas.inventario.isEmpty())
    }

    @Test fun limpar_fantasmas_deixa_token_valido_e_token_desconhecido() {
        val repo = RepositorioFalso(); val s = servico(repo)
        val (livre, _) = novoToken(repo); val (devolvido, _) = novoToken(repo)
        val estranho = UUID.randomUUID(); portas.inventario += estranho
        repo.aplicar(SkinAplicada(pokemon, gargula.colecao, gargula.id, devolvido, jogador, srv)).get()
        repo.devolver(devolvido, pokemon, jogador, srv).get()
        assertEquals(0, s.limparFantasmas(jogador).get())
        assertEquals(listOf(livre, devolvido, estranho), portas.inventario)
    }

    @Test fun limpar_fantasmas_sem_banco_nao_faz_nada() {
        val repo = RepositorioFalso(); val s = servico(repo); val (uid, _) = novoToken(repo)
        repo.aplicar(SkinAplicada(pokemon, gargula.colecao, gargula.id, uid, jogador, srv)).get()
        bancoOk = false
        assertEquals(0, s.limparFantasmas(jogador).get())
        assertEquals(listOf(uid), portas.inventario)
    }

    @Test fun reconciliar_poe_o_aspect_que_faltou_depois_de_uma_queda() {
        val repo = RepositorioFalso(); val s = servico(repo); val (uid, _) = novoToken(repo)
        repo.aplicar(SkinAplicada(pokemon, gargula.colecao, gargula.id, uid, jogador, srv)).get()   // banco gravou, aspect nao
        assertTrue(s.reconciliar(jogador, pokemon).get())
        assertEquals(setOf("servindocomamor"), portas.aspects)
        assertFalse(s.reconciliar(jogador, pokemon).get())
    }
}
