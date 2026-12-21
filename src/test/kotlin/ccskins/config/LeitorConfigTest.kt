package ccskins.config

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class LeitorConfigTest {
    private fun cfg(texto: String) = LeitorConfig.lerConfig(texto)
    private fun cat(texto: String) = LeitorConfig.lerCatalogo(texto)
    private fun erros(r: Resultado<*>) = (r as Resultado.Falha).erros

    @Test fun `config vazia usa o padrao`() {
        val c = (cfg("{}") as Resultado.Ok).valor
        assertEquals("minecraft:amethyst_shard", c.itemBase)
        assertEquals(Regra.RETORNAVEL, c.regra)
        assertEquals(0L, c.taxaRemocao)
    }

    @Test fun `regra e lida sem diferenciar maiusculas`() {
        assertEquals(Regra.CONSUMIVEL, (cfg("""{"regra":"consumivel"}""") as Resultado.Ok).valor.regra)
    }

    @Test fun `regra desconhecida e erro com o nome do campo`() {
        assertTrue(erros(cfg("""{"regra":"C"}""")).single().startsWith("regra:"))
    }

    @Test fun `item base com formato errado e erro`() {
        assertTrue(erros(cfg("""{"itemBase":"amethyst"}""")).single().startsWith("itemBase:"))
    }

    @Test fun `item base que colide com cosmetico nativo do Cobblemon e erro`() {
        assertTrue(erros(cfg("""{"itemBase":"minecraft:paper"}""")).single().contains("cosmetico nativo"))
    }

    @Test fun `taxa negativa e erro`() {
        assertTrue(erros(cfg("""{"taxaRemocao":-1}""")).single().startsWith("taxaRemocao:"))
    }

    @Test fun `json invalido nao estoura`() {
        assertTrue(erros(cfg("{")).single().startsWith("JSON invalido"))
    }

    private val skinOk = """{"id":"sca_01","colecao":"servindo_com_amor","especies":["Gligar","gliscor"],"customModelData":2001,"aspect":"servindocomamor","nome":"Gargula Amor"}"""

    @Test fun `catalogo valido normaliza especies em minusculas`() {
        val l = (cat("""{"skins":[$skinOk]}""") as Resultado.Ok).valor
        assertEquals(setOf("gligar", "gliscor"), l.single().especies)
    }

    @Test fun `catalogo vazio e erro`() {
        assertTrue(erros(cat("""{"skins":[]}""")).single().startsWith("skins:"))
    }

    @Test fun `id repetido e erro`() {
        val e = erros(cat("""{"skins":[$skinOk,${skinOk.replace("2001", "2002")}]}"""))
        assertTrue(e.any { it.contains("id repetido") })
    }

    @Test fun `custom model data repetido e erro`() {
        val e = erros(cat("""{"skins":[$skinOk,${skinOk.replace("sca_01", "sca_02")}]}"""))
        assertTrue(e.any { it.contains("customModelData repetido") })
    }

    @Test fun `skin sem especie e erro`() {
        val e = erros(cat("""{"skins":[${skinOk.replace("[\"Gligar\",\"gliscor\"]", "[]")}]}"""))
        assertTrue(e.any { it.contains("especies") })
    }

    @Test fun `skin sem aspect ou com custom model data zero e erro`() {
        val e = erros(cat("""{"skins":[${skinOk.replace("servindocomamor\"", "\"").replace("2001", "0")}]}"""))
        assertTrue(e.any { it.contains("aspect") } && e.any { it.contains("customModelData") })
    }

    @Test fun `catalogo padrao e valido e tem as 4 skins Amor`() {
        val l = (cat(CatalogoPadrao.JSON) as Resultado.Ok).valor
        assertEquals(listOf("sca_01", "sca_02", "sca_03", "sca_04"), l.map { it.id })
        assertTrue(l.all { it.aspect == "servindocomamor" && it.colecao == "servindo_com_amor" })
        assertEquals(setOf("mawile"), l.first { it.id == "sca_02" }.especies)
    }
}
