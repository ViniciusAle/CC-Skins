package ccskins.config

/** Catalogo inicial (colecao "Servindo com Amor", dados do repo pokelol); IDs e customModelData sao provisorios ate o dono confirmar. */
object CatalogoPadrao {
    val JSON = """
{
  "skins": [
    { "id": "sca_01", "colecao": "servindo_com_amor", "especies": ["gligar", "gliscor"], "customModelData": 2001, "aspect": "servindocomamor", "nome": "Gárgula Amor", "lore": ["Coleção Servindo com Amor", "Compatível: Gligar e Gliscor"] },
    { "id": "sca_02", "colecao": "servindo_com_amor", "especies": ["mawile"], "customModelData": 2002, "aspect": "servindocomamor", "nome": "Mandíbula Amor", "lore": ["Coleção Servindo com Amor", "Compatível: Mawile"] },
    { "id": "sca_03", "colecao": "servindo_com_amor", "especies": ["cherubi", "cherrim"], "customModelData": 2003, "aspect": "servindocomamor", "nome": "Sakura Amor", "lore": ["Coleção Servindo com Amor", "Compatível: Cherubi e Cherrim"] },
    { "id": "sca_04", "colecao": "servindo_com_amor", "especies": ["sneasel", "weavile", "sneasler"], "customModelData": 2004, "aspect": "servindocomamor", "nome": "Tox Amor", "lore": ["Coleção Servindo com Amor", "Compatível: Sneasel, Weavile e Sneasler"] }
  ]
}
""".trimStart()
}
