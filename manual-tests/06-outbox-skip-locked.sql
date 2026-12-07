-- OUTBOX: dois relays rodando ao mesmo tempo, sem pegar o mesmo evento.
-- PARE A API antes: o relay dela publicaria os eventos em até 2 segundos.
-- Antes: 00-preparar.sql. Dois terminais; rode um bloco por vez, na ordem.

-- [A] Cria 4 eventos pendentes.
insert into outbox_event (aggregate_type, aggregate_id, event_type, payload)
select 'Lab', n::text, 'LabEvent', '{}' from generate_series(1, 4) n;

-- [A] O relay A pega 2 eventos: 1 e 2.
begin;
select aggregate_id from outbox_event
where aggregate_type = 'Lab' and published_at is null
order by id limit 2 for update skip locked;

-- [B] O relay B não espera: pula os travados e pega 3 e 4.
begin;
select aggregate_id from outbox_event
where aggregate_type = 'Lab' and published_at is null
order by id limit 2 for update skip locked;

-- [B] O relay B publica os dele.
update outbox_event set published_at = now() where aggregate_type = 'Lab' and aggregate_id in ('3', '4');
commit;

-- [A] O relay A "cai" antes do commit. Os eventos 1 e 2 continuam pendentes e serão reenviados.
--     Isso é o at-least-once: nada se perde, mas pode repetir.
rollback;
select aggregate_id, published_at is not null as publicado
from outbox_event where aggregate_type = 'Lab' order by id;

-- Para pensar: tire o "skip locked" do B e repita. O que acontece com ele?
