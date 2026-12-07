-- IDEMPOTÊNCIA: a mesma chave chega duas vezes ao mesmo tempo (BookingCreation.create).
-- Antes: 00-preparar.sql. Dois terminais; rode um bloco por vez, na ordem.

-- [A] Primeira requisição: grava a chave, ainda sem commit.
begin;
insert into booking (idempotency_key, request_hash, room_type_id, guest_name, check_in, check_out, status)
values ('lab-chave', 'hash', 9001, 'Ana', '2030-01-01', '2030-01-02', 'PENDING');

-- [B] Requisição repetida. TRAVA no índice unique, esperando o A decidir.
begin;
insert into booking (idempotency_key, request_hash, room_type_id, guest_name, check_in, check_out, status)
values ('lab-chave', 'hash', 9001, 'Ana', '2030-01-01', '2030-01-02', 'PENDING');

-- [A] Commit. O B recebe na hora "duplicate key value violates unique constraint".
commit;

-- [B] Tente ler: "current transaction is aborted". Depois do erro, esta transação não serve mais.
--     Por isso o catch do BookingService fica FORA da transação.
select id from booking where idempotency_key = 'lab-chave';

-- [B] Numa transação nova a leitura funciona. Esse é o replay.
rollback;
select id, guest_name, status from booking where idempotency_key = 'lab-chave';

-- Para pensar: e se o A fizesse ROLLBACK? Prepare de novo e teste.
