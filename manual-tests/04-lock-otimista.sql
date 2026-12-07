-- LOCK OTIMISTA: o que o @Version do Booking faz por baixo.
-- Antes: 00-preparar.sql. Dois terminais; rode um bloco por vez, na ordem.

-- [A] Cria uma reserva na versão 0.
insert into booking (idempotency_key, request_hash, room_type_id, guest_name, check_in, check_out, status)
values ('lab-otimista', 'hash', 9001, 'Ana', '2030-01-01', '2030-01-02', 'PENDING');

-- [A] Lê a reserva: PENDING, versão 0.
select status, version from booking where idempotency_key = 'lab-otimista';
-- [B] Lê a mesma coisa. Nenhum dos dois travou nada.
select status, version from booking where idempotency_key = 'lab-otimista';

-- [A] Cancela, conferindo a versão que leu. Esperado: UPDATE 1
update booking set status = 'CANCELLED', version = version + 1
where idempotency_key = 'lab-otimista' and version = 0;

-- [B] Tenta confirmar com a leitura antiga. Esperado: UPDATE 0
-- É aqui que o Hibernate lança OptimisticLockException, e a API responde 409.
update booking set status = 'CONFIRMED', version = version + 1
where idempotency_key = 'lab-otimista' and version = 0;

-- [B] O cancelamento foi preservado: CANCELLED, versão 1.
select status, version from booking where idempotency_key = 'lab-otimista';

-- Para pensar: sem o "and version = 0", o que o B teria feito com a reserva cancelada?
