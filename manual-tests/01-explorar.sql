-- Conhecer as tabelas e como elas se ligam. Um terminal só; não altera nada.
-- [A]
-- Hotel -> tipos de quarto
select h.name as hotel, rt.id as room_type_id, rt.name as quarto, rt.capacity
from hotel h join room_type rt on rt.hotel_id = h.id
order by rt.id;

-- Estoque: uma linha por tipo de quarto e por noite
select room_type_id, stay_date, total, available
from inventory where room_type_id = 2 order by stay_date limit 5;

-- Reserva -> noites que ela ocupa. Não há FK: a ligação é room_type_id + intervalo de datas.
-- Repare no "<": o dia do check-out não é uma diária.
select b.id, b.guest_name, b.status, b.version, i.stay_date as noite, i.available
from booking b
join inventory i on i.room_type_id = b.room_type_id
                and i.stay_date >= b.check_in and i.stay_date < b.check_out
order by b.id desc, i.stay_date limit 10;

-- Eventos gravados pela API
select id, event_type, aggregate_id, created_at, published_at
from outbox_event order by id desc limit 10;
