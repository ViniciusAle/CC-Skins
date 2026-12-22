package ccskins.servico

import ccskins.api.EmissaoSkin
import ccskins.config.Skin
import ccskins.model.SkinAplicada
import ccskins.model.StatusToken
import ccskins.repo.RepositorioFalso
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.util.UUID

class ServicoApiTest {
    private val gargula = Skin("sca_01_gargula", "servindo_com_amor", setOf("gligar", "gliscor"), 2001, "servindocomamor", "Gargula Amor")
    private val repo = RepositorioFalso()
    private var banco = true
    private val api = ServicoApi(repo, { listOf(gargula) }, "crates-1", { banco })
    private val dono = UUID.randomUUID()
    private val uid = UUID.randomUUID()

    private fun ok(r: EmissaoSkin) = r as EmissaoSkin.Ok
    private fun erro(r: EmissaoSkin) = (r as EmissaoSkin.Erro).motivo

    @Test fun consultas_do_catalogo() {
        assertTrue(api.existe("sca_01_gargula")); assertFalse(api.existe("xx"))
        assertEquals(listOf("gligar", "gliscor"), api.especiesDe("sca_01_gargula"))
        assertTrue(api.especiesDe("xx").isEmpty())
        assertEquals("Gargula Amor", api.nomeDe("sca_01_gargula"))
        assertEquals("xx", api.nomeDe("xx"))
    }

    @Test fun emitir_registra_o_token_UNUSED() {
        val r = ok(api.emitir(uid, "sca_01_gargula", dono, null).get())
        assertEquals(uid, r.uid); assertEquals("gligar", r.especie); assertFalse(r.jaExistia)
        assertEquals(StatusToken.UNUSED, repo.statusDoToken(uid).get())
    }

    @Test fun repetir_o_mesmo_uid_devolve_o_mesmo_resultado_sem_criar_outra_linha() {
        val a = ok(api.emitir(uid, "sca_01_gargula", dono, "gliscor").get())
        val b = ok(api.emitir(uid, "sca_01_gargula", dono, "gliscor").get())
        assertFalse(a.jaExistia); assertTrue(b.jaExistia)
        assertEquals(a.copy(jaExistia = true), b)
        assertEquals(1, repo.auditoria(uid, null, 10).get().size)
    }

    @Test fun repetir_sem_informar_a_especie_vale_quando_o_padrao_confere() {
        ok(api.emitir(uid, "sca_01_gargula", dono, null).get())
        assertTrue(ok(api.emitir(uid, "sca_01_gargula", dono, null).get()).jaExistia)
    }

    @Test fun uid_usado_com_outra_skin_ou_dono_ou_especie_e_erro() {
        ok(api.emitir(uid, "sca_01_gargula", dono, "gligar").get())
        assertTrue(erro(api.emitir(uid, "sca_01_gargula", UUID.randomUUID(), "gligar").get()).contains("outro"))
        assertTrue(erro(api.emitir(uid, "sca_01_gargula", dono, "gliscor").get()).contains("outro"))
        val outra = ServicoApi(repo, { listOf(gargula, gargula.copy(id = "sca_02")) }, "crates-1", { banco })
        assertTrue(erro(outra.emitir(uid, "sca_02", dono, "gligar").get()).contains("outro"))
        assertEquals(1, repo.auditoria(uid, null, 10).get().size)
    }

    @Test fun repetir_depois_de_aplicado_ainda_devolve_o_resultado_original() {
        ok(api.emitir(uid, "sca_01_gargula", dono, null).get())
        repo.aplicar(SkinAplicada(UUID.randomUUID(), gargula.colecao, gargula.id, uid, dono, "crates-1")).get()
        assertTrue(ok(api.emitir(uid, "sca_01_gargula", dono, null).get()).jaExistia)
    }

    @Test fun entradas_invalidas_viram_erro_e_nada_e_gravado() {
        assertTrue(erro(api.emitir(uid, "xx", dono, null).get()).contains("xx"))
        assertTrue(erro(api.emitir(uid, "sca_01_gargula", dono, "pikachu").get()).contains("pikachu"))
        assertNull(repo.statusDoToken(uid).get())
    }

    @Test fun sem_banco_recusa_e_nao_muda_nada() {
        banco = false
        assertTrue(erro(api.emitir(uid, "sca_01_gargula", dono, null).get()).contains("indisponivel"))
        banco = true
        assertNull(repo.statusDoToken(uid).get())
    }

    @Test fun dados_para_o_stack_so_de_token_livre() {
        ok(api.emitir(uid, "sca_01_gargula", dono, "gliscor").get())
        val d = api.dadosParaStack(uid).get()!!
        assertEquals(gargula, d.skin); assertEquals("gliscor", d.especie); assertEquals(uid, d.uid)
        assertNull(api.dadosParaStack(UUID.randomUUID()).get())
        repo.aplicar(SkinAplicada(UUID.randomUUID(), gargula.colecao, gargula.id, uid, dono, "crates-1")).get()
        assertNull(api.dadosParaStack(uid).get())
    }

    @Test fun token_sem_especie_gravada_usa_a_primeira_da_skin() {
        repo.emitirToken(uid, "sca_01_gargula", dono, "crates-1", null).get()
        assertEquals("gligar", api.dadosParaStack(uid).get()!!.especie)
    }

    @Test fun emitir_com_sucesso_deixa_o_cache_pronto_para_o_stack_sincrono() {
        assertNull(api.dadosEmCache(uid))
        ok(api.emitir(uid, "sca_01_gargula", dono, "gliscor").get())
        assertEquals(DadosParaStack(gargula, "gliscor", uid), api.dadosEmCache(uid))
    }

    @Test fun repetir_o_emitir_tambem_enche_o_cache_e_erro_nao() {
        ok(api.emitir(uid, "sca_01_gargula", dono, null).get())
        val novo = ServicoApi(repo, { listOf(gargula) }, "crates-1", { banco })   // "reinicio": cache vazio
        assertNull(novo.dadosEmCache(uid))
        ok(novo.emitir(uid, "sca_01_gargula", dono, null).get())
        assertEquals("gligar", novo.dadosEmCache(uid)!!.especie)
        val outro = UUID.randomUUID()
        novo.emitir(outro, "xx", dono, null).get()
        assertNull(novo.dadosEmCache(outro))
    }

    @Test fun preparar_carrega_do_banco_para_o_cache_so_se_o_token_estiver_livre() {
        ok(api.emitir(uid, "sca_01_gargula", dono, "gliscor").get())
        val novo = ServicoApi(repo, { listOf(gargula) }, "crates-1", { banco })
        assertTrue(novo.preparar(uid).get())
        assertEquals("gliscor", novo.dadosEmCache(uid)!!.especie)
        assertFalse(novo.preparar(UUID.randomUUID()).get())
        val aplicado = UUID.randomUUID()
        ok(api.emitir(aplicado, "sca_01_gargula", dono, null).get())
        repo.aplicar(SkinAplicada(UUID.randomUUID(), gargula.colecao, gargula.id, aplicado, dono, "crates-1")).get()
        assertFalse(novo.preparar(aplicado).get())
        assertNull(novo.dadosEmCache(aplicado))
    }

    @Test fun cache_e_limitado_e_descarta_os_mais_antigos() {
        val pequeno = ServicoApi(repo, { listOf(gargula) }, "crates-1", { banco }, limiteCache = 2)
        val ids = List(3) { UUID.randomUUID() }
        ids.forEach { ok(pequeno.emitir(it, "sca_01_gargula", dono, null).get()) }
        assertNull(pequeno.dadosEmCache(ids[0]))
        assertEquals(ids[2], pequeno.dadosEmCache(ids[2])!!.uid)
    }
}

