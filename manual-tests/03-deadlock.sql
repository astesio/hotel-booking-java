-- DEADLOCK: cada um segura a noite que o outro quer. Depois, a correção (lockNights).
-- Antes: 00-preparar.sql. Dois terminais; rode um bloco por vez, na ordem.

-- ===== PARTE 1: o problema =====
-- [A] Trava a noite 1.
begin;
update inventory set available = available - 1 where room_type_id = 9001 and stay_date = '2030-01-01';

-- [B] Trava a noite 2.
begin;
update inventory set available = available - 1 where room_type_id = 9001 and stay_date = '2030-01-02';

-- [A] Quer a noite 2: espera o B.
update inventory set available = available - 1 where room_type_id = 9001 and stay_date = '2030-01-02';

-- [B] Quer a noite 1: ninguém mais anda. Após cerca de 1 s (deadlock_timeout), o Postgres
--     cancela um dos dois com "ERROR: deadlock detected", e o outro segue.
update inventory set available = available - 1 where room_type_id = 9001 and stay_date = '2030-01-01';

-- [A] Desfaz tudo.
rollback;
-- [B] Desfaz tudo.
rollback;

-- ===== PARTE 2: a correção =====
-- Todos travam as noites na MESMA ordem (por data) antes de alterar.
-- [A] Trava as noites 1 e 2.
begin;
select id, stay_date from inventory
where room_type_id = 9001 and stay_date >= '2030-01-01' and stay_date < '2030-01-03'
order by stay_date for update;

-- [B] Quer as mesmas noites. Espera já na primeira, sem segurar nada que o A precise.
begin;
select id, stay_date from inventory
where room_type_id = 9001 and stay_date >= '2030-01-01' and stay_date < '2030-01-03'
order by stay_date for update;

-- [A] Faz a reserva e libera.
update inventory set available = available - 1
where room_type_id = 9001 and stay_date >= '2030-01-01' and stay_date < '2030-01-03' and available > 0;
commit;

-- [B] Destravou sem erro. O UPDATE devolve 0: esgotado, mas sem deadlock.
update inventory set available = available - 1
where room_type_id = 9001 and stay_date >= '2030-01-01' and stay_date < '2030-01-03' and available > 0;
rollback;
