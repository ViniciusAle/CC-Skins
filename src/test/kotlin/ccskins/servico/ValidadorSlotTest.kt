package ccskins.servico

import ccskins.config.Skin
import ccskins.model.DadosToken
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import java.util.UUID

class ValidadorSlotTest {
    private val gargula = Skin("sca_01", "servindo_com_amor", setOf("gligar", "gliscor"), 2001, "servindocomamor", "Gargula Amor")
    private val sakura = Skin("sca_03", "servindo_com_amor", setOf("cherubi", "cherrim"), 2003, "servindocomamor", "Sakura Amor")
    private val catalogo = listOf(gargula, sakura)
    private fun token(s: Skin = gargula, uid: UUID? = UUID.randomUUID(), cmd: Int = s.customModelData) = DadosToken(s.id, "gligar", s.colecao, uid, cmd)

    @Test fun token_valido_na_especie_da_skin_passa() = assertNull(ValidadorSlot.validar(token(), catalogo, "gligar"))

    @Test fun token_serve_para_toda_a_linha_evolutiva() = assertNull(ValidadorSlot.validar(token(), catalogo, "Gliscor"))

    @Test fun item_sem_cc_skin_e_recusado() = assertEquals(Recusa.NAO_E_TOKEN, ValidadorSlot.validar(null, catalogo, "gligar"))

    @Test fun token_da_sakura_num_gligar_e_recusado() = assertEquals(Recusa.ESPECIE_INCOMPATIVEL, ValidadorSlot.validar(token(sakura), catalogo, "gligar"))

    @Test fun skin_fora_do_catalogo_e_recusada() =
        assertEquals(Recusa.SKIN_DESCONHECIDA, ValidadorSlot.validar(DadosToken("sca_99", "gligar", "x", UUID.randomUUID(), 9), catalogo, "gligar"))

    @Test fun model_data_diferente_do_catalogo_e_adulterado() = assertEquals(Recusa.TOKEN_ADULTERADO, ValidadorSlot.validar(token(cmd = 7), catalogo, "gligar"))

    @Test fun token_sem_uid_e_recusado() = assertEquals(Recusa.TOKEN_SEM_UID, ValidadorSlot.validar(token(uid = null), catalogo, "gligar"))
}
