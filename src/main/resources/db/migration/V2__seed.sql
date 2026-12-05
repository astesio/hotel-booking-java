-- Demo data for local runs: one hotel, two room types, one year of inventory.
insert into hotel (id, name, city) values (1, 'Pousada Serra Azul', 'Tiradentes');
select setval('hotel_id_seq', 1);

insert into room_type (id, hotel_id, name, capacity) values
    (1, 1, 'Standard Double', 2),
    (2, 1, 'Family Suite', 4);
select setval('room_type_id_seq', 2);

insert into inventory (room_type_id, stay_date, total, available)
select rt.id, d::date, rt.total, rt.total
from (values (1, 5), (2, 1)) as rt (id, total)
cross join generate_series(current_date, current_date + 365, interval '1 day') as d;
