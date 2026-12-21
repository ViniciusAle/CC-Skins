package ccskins.repo

/** DDL das tabelas do CCSkins no MySQL do Core. `CREATE TABLE IF NOT EXISTS`: seguro rodar a cada subida. */
object Esquema {
    /** Migracao para bancos que ja tinham `ccskins_tokens` sem a coluna (o `RepositorioMySql` so roda se faltar). */
    const val ADICIONAR_ESPECIE = "ALTER TABLE ccskins_tokens ADD COLUMN species VARCHAR(64) NULL AFTER owner_uuid"

    val COMANDOS: List<String> = listOf(
        """
        CREATE TABLE IF NOT EXISTS ccskins_tokens (
          uid CHAR(36) NOT NULL PRIMARY KEY,
          skin_id VARCHAR(64) NOT NULL,
          owner_uuid CHAR(36) NULL,
          species VARCHAR(64) NULL,
          status VARCHAR(12) NOT NULL,
          server_id VARCHAR(64) NOT NULL,
          created_at DATETIME(3) NOT NULL,
          updated_at DATETIME(3) NOT NULL,
          KEY idx_dono (owner_uuid, status)
        ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
        """,
        """
        CREATE TABLE IF NOT EXISTS ccskins_applied (
          pokemon_uuid CHAR(36) NOT NULL,
          collection VARCHAR(64) NOT NULL,
          skin_id VARCHAR(64) NOT NULL,
          token_uid CHAR(36) NOT NULL,
          owner_uuid CHAR(36) NOT NULL,
          server_id VARCHAR(64) NOT NULL,
          applied_at DATETIME(3) NOT NULL,
          PRIMARY KEY (pokemon_uuid, collection),
          UNIQUE KEY uq_token (token_uid)
        ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
        """,
        """
        CREATE TABLE IF NOT EXISTS ccskins_audit (
          id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
          ts DATETIME(3) NOT NULL,
          server_id VARCHAR(64) NOT NULL,
          actor_uuid CHAR(36) NULL,
          action VARCHAR(12) NOT NULL,
          token_uid CHAR(36) NULL,
          pokemon_uuid CHAR(36) NULL,
          skin_id VARCHAR(64) NULL,
          detail VARCHAR(255) NOT NULL DEFAULT '',
          KEY idx_token (token_uid, id),
          KEY idx_ator (actor_uuid, id)
        ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
        """,
    )
}
