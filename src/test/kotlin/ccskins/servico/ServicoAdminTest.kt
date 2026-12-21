package ccskins.servico

import ccskins.config.Skin
import ccskins.model.AcaoAuditoria
import ccskins.model.SkinAplicada
import ccskins.model.StatusToken
import ccskins.repo.RepositorioFalso
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.util.UUID

class ServicoAdminTest {
    private val admin = UUID.randomUUID()
    private val alvo = UUID.randomUUID()
    private val gargula = Skin("sca_01", "servindo_com_amor", setOf("gligar", "gliscor"), 2001, "servindocomamor", "Gargula Amor")
    private val repo = RepositorioFalso()
    private var banco = true
    private val s = ServicoAdmin(repo, { listOf(gargula) }, "survival-1", { banco })

    private fun ok(r: ResultadoEmissao) = r as ResultadoEmissao.Ok
    private fun erro(r: ResultadoEmissao) = (r as ResultadoEmissao.Erro).mensagem

    @Test fun emitir_registra_cada_token_UNUSED_com_uid_proprio() {
        val r = ok(s.emitir(admin, "sca_01", 3, alvo, null).get())
        assertEquals(gargula, r.skin)
        assertEquals(3, r.uids.toSet().size)
        r.uids.forEach { assertEquals(StatusToken.UNUSED, repo.statusDoToken(it).get()) }
        assertEquals(3, repo.auditoria(null, admin, 10).get().count { it.acao == AcaoAuditoria.EMITIDO })
    }

    @Test fun especie_escolhida_vem_do_catalogo_e_o_padrao_e_a_primeira() {
        assertEquals("gliscor", ok(s.emitir(admin, "sca_01", 1, alvo, "Gliscor").get()).especie)
        assertEquals("gligar", ok(s.emitir(admin, "sca_01", 1, alvo, null).get()).especie)
    }

    @Test fun skin_desconhecida_e_erro() = assertTrue(erro(s.emitir(admin, "xx", 1, alvo, null).get()).contains("xx"))

    @Test fun especie_fora_da_skin_e_erro() = assertTrue(erro(s.emitir(admin, "sca_01", 1, alvo, "pikachu").get()).contains("pikachu"))

    @Test fun quantidade_fora_de_1_a_16_e_erro() {
        assertTrue(erro(s.emitir(admin, "sca_01", 0, alvo, null).get()).contains("quantidade"))
        assertTrue(erro(s.emitir(admin, "sca_01", 17, alvo, null).get()).contains("quantidade"))
    }

    @Test fun sem_banco_nao_emite_nada() {
        banco = false
        assertTrue(erro(s.emitir(admin, "sca_01", 1, alvo, null).get()).contains("indisponivel"))
        assertTrue(repo.auditoria(null, null, 10).get().isEmpty())
    }

    @Test fun revogar_token_livre_vale_e_aplicado_nao() {
        val uid = ok(s.emitir(admin, "sca_01", 1, alvo, null).get()).uids.single()
        assertTrue(s.revogar(admin, uid).get())
        val aplicado = ok(s.emitir(admin, "sca_01", 1, alvo, null).get()).uids.single()
        repo.aplicar(SkinAplicada(UUID.randomUUID(), gargula.colecao, gargula.id, aplicado, alvo, "survival-1")).get()
        assertFalse(s.revogar(admin, aplicado).get())
    }

    @Test fun linhas_de_auditoria_mostram_acao_skin_e_token() {
        val uid = ok(s.emitir(admin, "sca_01", 1, alvo, null).get()).uids.single()
        val linha = ServicoAdmin.formatar(repo.auditoria(uid, null, 1).get().single())
        assertTrue(linha.contains("EMITIDO") && linha.contains("sca_01") && linha.contains(uid.toString().take(8)), linha)
    }
}
