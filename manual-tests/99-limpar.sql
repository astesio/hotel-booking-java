-- Remove todos os dados do laboratório.
-- [A]
delete from outbox_event where aggregate_type = 'Lab';
delete from booking   where room_type_id = 9001;
delete from inventory where room_type_id = 9001;
delete from room_type where id = 9001;
delete from hotel     where id = 9001;
