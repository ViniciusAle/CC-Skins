package ccskins.repo

import ccskins.model.AcaoAuditoria
import ccskins.model.SkinAplicada
import ccskins.model.StatusToken
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.util.UUID

/** Contrato que toda implementacao de [RepositorioSkins] cumpre (o falso aqui; o MySQL real e testado a mao). */
abstract class RepositorioContrato {
    protected abstract fun criar(): RepositorioSkins

    private val repo by lazy { criar() }
    private val dono = UUID.randomUUID()
    private val outro = UUID.randomUUID()
    private val srv = "survival-1"

    private fun token(skin: String = "sca_01"): UUID = UUID.randomUUID().also { assertTrue(repo.emitirToken(it, skin, dono, srv, null).get()) }
    private fun aplicada(uid: UUID, pokemon: UUID = UUID.randomUUID(), colecao: String = "servindo_com_amor") =
        SkinAplicada(pokemon, colecao, "sca_01", uid, dono, srv)

    @Test fun emitir_registra_UNUSED_e_repetir_o_uid_devolve_false() {
        val uid = token()
        assertEquals(StatusToken.UNUSED, repo.statusDoToken(uid).get())
        assertFalse(repo.emitirToken(uid, "sca_01", dono, srv, null).get())
    }

    @Test fun token_desconhecido_tem_status_null() = assertNull(repo.statusDoToken(UUID.randomUUID()).get())

    @Test fun aplicar_marca_APPLIED_e_grava_a_skin() {
        val uid = token(); val a = aplicada(uid)
        assertTrue(repo.aplicar(a).get())
        assertEquals(StatusToken.APPLIED, repo.statusDoToken(uid).get())
        assertEquals(listOf(a), repo.skinsDoPokemon(a.pokemon).get())
    }

    @Test fun mesmo_token_em_dois_Pokemon_so_um_vence() {
        val uid = token(); val a = aplicada(uid); val b = aplicada(uid)
        assertTrue(repo.aplicar(a).get())
        assertFalse(repo.aplicar(b).get())
        assertTrue(repo.skinsDoPokemon(b.pokemon).get().isEmpty())
    }

    @Test fun token_desconhecido_nao_aplica() = assertFalse(repo.aplicar(aplicada(UUID.randomUUID())).get())

    @Test fun Pokemon_com_skin_da_mesma_colecao_recusa_e_o_token_continua_livre() {
        val pk = UUID.randomUUID()
        assertTrue(repo.aplicar(aplicada(token(), pk)).get())
        val segundo = token()
        assertFalse(repo.aplicar(aplicada(segundo, pk)).get())
        assertEquals(StatusToken.UNUSED, repo.statusDoToken(segundo).get())
    }

    @Test fun Pokemon_aceita_skins_de_colecoes_diferentes() {
        val pk = UUID.randomUUID()
        assertTrue(repo.aplicar(aplicada(token(), pk, "colecao_a")).get())
        assertTrue(repo.aplicar(aplicada(token(), pk, "colecao_b")).get())
        assertEquals(2, repo.skinsDoPokemon(pk).get().size)
    }

    @Test fun devolver_volta_o_token_ao_dono_novo_e_apaga_a_skin() {
        val uid = token(); val a = aplicada(uid)
        repo.aplicar(a).get()
        assertTrue(repo.devolver(uid, a.pokemon, outro, srv).get())
        assertEquals(StatusToken.RETURNED, repo.statusDoToken(uid).get())
        assertTrue(repo.skinsDoPokemon(a.pokemon).get().isEmpty())
    }

    @Test fun devolver_duas_vezes_so_a_primeira_vale() {
        val uid = token(); val a = aplicada(uid)
        repo.aplicar(a).get()
        assertTrue(repo.devolver(uid, a.pokemon, dono, srv).get())
        assertFalse(repo.devolver(uid, a.pokemon, dono, srv).get())
    }

    @Test fun devolver_com_Pokemon_errado_nao_muda_nada() {
        val uid = token(); val a = aplicada(uid)
        repo.aplicar(a).get()
        assertFalse(repo.devolver(uid, UUID.randomUUID(), dono, srv).get())
        assertEquals(StatusToken.APPLIED, repo.statusDoToken(uid).get())
        assertEquals(1, repo.skinsDoPokemon(a.pokemon).get().size)
    }

    @Test fun token_devolvido_pode_ser_aplicado_de_novo() {
        val uid = token(); val a = aplicada(uid)
        repo.aplicar(a).get(); repo.devolver(uid, a.pokemon, dono, srv).get()
        assertTrue(repo.aplicar(aplicada(uid)).get())
    }

    @Test fun revogar_token_livre_e_depois_nao_aplica() {
        val uid = token()
        assertTrue(repo.revogar(uid, null, srv).get())
        assertEquals(StatusToken.REVOKED, repo.statusDoToken(uid).get())
        assertFalse(repo.aplicar(aplicada(uid)).get())
        assertFalse(repo.revogar(uid, null, srv).get())
    }

    @Test fun revogar_token_aplicado_nao_e_permitido() {
        val uid = token(); repo.aplicar(aplicada(uid)).get()
        assertFalse(repo.revogar(uid, null, srv).get())
        assertEquals(StatusToken.APPLIED, repo.statusDoToken(uid).get())
    }

    @Test fun aplicar_devolver_e_emitir_geram_auditoria_do_mais_novo_para_o_mais_antigo() {
        val uid = token(); val a = aplicada(uid)
        repo.aplicar(a).get(); repo.devolver(uid, a.pokemon, dono, srv).get()
        val acoes = repo.auditoria(uid, null, 10).get().map { it.acao }
        assertEquals(listOf(AcaoAuditoria.REMOVIDO, AcaoAuditoria.APLICADO, AcaoAuditoria.EMITIDO), acoes)
    }

    @Test fun auditoria_respeita_limite_e_filtro_por_ator() {
        val uid = token()
        repo.auditar(AcaoAuditoria.RECUSADO, srv, outro, uid, null, "sca_01", "especie incompativel").get()
        assertEquals(1, repo.auditoria(null, outro, 10).get().size)
        assertEquals(1, repo.auditoria(uid, null, 1).get().size)
    }
    @Test fun buscarToken_devolve_skin_dono_especie_e_status() {
        val uid = UUID.randomUUID()
        assertTrue(repo.emitirToken(uid, "sca_01", dono, srv, null, "gliscor").get())
        val r = repo.buscarToken(uid).get()!!
        assertEquals("sca_01", r.skinId); assertEquals(dono, r.dono); assertEquals("gliscor", r.especie); assertEquals(StatusToken.UNUSED, r.status)
        assertNull(repo.buscarToken(UUID.randomUUID()).get())
        assertNull(repo.buscarToken(token()).get()!!.especie)
    }
}
