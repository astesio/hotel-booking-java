-- ROLLBACK e CONSTRAINTS: o banco como última defesa.
-- Antes: 00-preparar.sql. Um terminal só; rode um bloco por vez. Os erros são esperados.

-- [A] Esgota a noite do meio.
update inventory set available = 0 where room_type_id = 9001 and stay_date = '2030-01-02';

-- [A] Tenta reservar 3 noites. Esperado: UPDATE 2. Faltou uma.
begin;
update inventory set available = available - 1
where room_type_id = 9001 and stay_date >= '2030-01-01' and stay_date < '2030-01-04' and available > 0;

-- [A] 2 é diferente de 3, então desfaz. As noites 1 e 3 voltam para 1.
rollback;
select stay_date, available from inventory where room_type_id = 9001 order by stay_date;

-- [A] Código com bug, sem o "available > 0". O CHECK recusa: inventory_available_range
update inventory set available = available - 1 where room_type_id = 9001 and stay_date = '2030-01-02';

-- [A] Check-out antes do check-in. O CHECK recusa: booking_dates_ck
insert into booking (idempotency_key, request_hash, room_type_id, guest_name, check_in, check_out, status)
values ('lab-datas', 'hash', 9001, 'Ana', '2030-01-03', '2030-01-01', 'PENDING');

-- [A] Quarto que não existe. A FK recusa: booking_room_type_id_fkey
insert into booking (idempotency_key, request_hash, room_type_id, guest_name, check_in, check_out, status)
values ('lab-fk', 'hash', 999999, 'Ana', '2030-01-01', '2030-01-02', 'PENDING');
