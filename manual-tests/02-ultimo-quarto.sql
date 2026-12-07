-- LOCK DE LINHA: duas pessoas disputam o último quarto (InventoryRepository.hold).
-- Antes: 00-preparar.sql. Dois terminais; rode um bloco por vez, na ordem.

-- [A] Pega o último quarto, mas ainda sem commit.
begin;
update inventory set available = available - 1
where room_type_id = 9001 and stay_date = '2030-01-01' and available > 0;
-- Esperado: UPDATE 1

-- [B] Tenta pegar o mesmo quarto. O terminal TRAVA: está esperando o A.
begin;
update inventory set available = available - 1
where room_type_id = 9001 and stay_date = '2030-01-01' and available > 0;

-- [A] Quem está esperando quem?
select pid, pg_blocking_pids(pid) as bloqueado_por, left(query, 50) as comando
from pg_stat_activity where cardinality(pg_blocking_pids(pid)) > 0;

-- [A] Um SELECT comum não espera. Mostra 0, porque o A enxerga a própria alteração.
select available from inventory where room_type_id = 9001 and stay_date = '2030-01-01';

-- [A] Libera a trava. Olhe o terminal B na mesma hora.
commit;

-- [B] O B destravou com "UPDATE 0": o Postgres releu a linha e available já era 0.
-- É esse 0 que o Java compara com o número de noites para lançar NoAvailabilityException.
rollback;

-- Para pensar: e se o A fizesse ROLLBACK no lugar do COMMIT? Prepare de novo e teste.
