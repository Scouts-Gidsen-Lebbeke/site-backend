alter table membership add column registration_requested bit not null default 0;

update membership set registration_requested = paid;
