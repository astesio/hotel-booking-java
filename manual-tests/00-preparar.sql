-- Cria (ou zera) os dados do laboratório. Rode antes de cada exercício.
-- Usa o hotel 9001 e o quarto 9001, em janeiro de 2030. Não mexe nos outros dados.
-- [A]
delete from outbox_event where aggregate_type = 'Lab';
delete from booking   where room_type_id = 9001;
delete from inventory where room_type_id = 9001;
delete from room_type where id = 9001;
delete from hotel     where id = 9001;

insert into hotel (id, name, city) values (9001, 'Hotel Laboratorio', 'Teste');
insert into room_type (id, hotel_id, name, capacity) values (9001, 9001, 'Quarto Lab', 2);

-- 1 quarto por noite, em 3 noites: sempre existe um "último quarto" para disputar.
insert into inventory (room_type_id, stay_date, total, available) values
  (9001, '2030-01-01', 1, 1),
  (9001, '2030-01-02', 1, 1),
  (9001, '2030-01-03', 1, 1);

select stay_date, total, available from inventory where room_type_id = 9001 order by stay_date;
