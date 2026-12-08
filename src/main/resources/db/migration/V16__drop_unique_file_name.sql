-- Nazwa pliku moze sie powtarzac (np. faktura.pdf przy dwoch urzadzeniach) - w S3 pliki rozroznia
-- UUID w kluczu (kolumna url). Tabela `files` powstala przed Flywayem, wiec indeks usuwamy tylko,
-- gdy istnieje (na swiezej lub juz poprawionej bazie migracja nic nie robi).
SET @has_index := (SELECT COUNT(*)
                   FROM information_schema.statistics
                   WHERE table_schema = DATABASE()
                     AND table_name = 'files'
                     AND index_name = 'files_pk'
                     AND non_unique = 0);

SET @ddl := IF(@has_index > 0, 'ALTER TABLE files DROP INDEX files_pk', 'SELECT 1');

PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
