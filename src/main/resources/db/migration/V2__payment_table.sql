create table payment
(
    id                  int auto_increment
        primary key,
    created_by          varchar(255) null,
    created_date        datetime(6)  null,
    last_modified_by    varchar(255) null,
    last_modified_date  datetime(6)  null,
    version             int          not null,
    owner_type          varchar(50)  not null,
    owner_id            int          not null,
    amount              double       not null,
    description         varchar(255) not null,
    provider_payment_id varchar(255) null,
    status              varchar(20)  not null,
    constraint uk_payment_owner
        unique (owner_type, owner_id),
    constraint uk_payment_provider_payment_id
        unique (provider_payment_id)
);

insert into payment (created_by, created_date, last_modified_by, last_modified_date, version, owner_type, owner_id,
                     amount, description, provider_payment_id, status)
select m.created_by,
       m.created_date,
       m.last_modified_by,
       m.last_modified_date,
       m.version,
       'MEMBERSHIP',
       m.id,
       m.price,
       if(p.start is null or p.end is null, 'Lidgeld',
          concat('Lidgeld ', date_format(p.start, '%d/%m/%Y'), ' - ', date_format(p.end, '%d/%m/%Y'))),
       m.payment_id,
       if(m.paid, 'PAID', 'OPEN')
from membership m
         left join membership_period p on p.id = m.period_id
where m.payment_id is not null;

insert into payment (created_by, created_date, last_modified_by, last_modified_date, version, owner_type, owner_id,
                     amount, description, provider_payment_id, status)
select r.created_by,
       r.created_date,
       r.last_modified_by,
       r.last_modified_date,
       r.version,
       'ACTIVITY_REGISTRATION',
       r.id,
       r.price,
       coalesce(a.name, 'Activiteit'),
       r.payment_id,
       if(r.paid, 'PAID', 'OPEN')
from activity_registration r
         left join activity a on a.id = r.subscribable_id
where r.payment_id is not null;

insert into payment (created_by, created_date, last_modified_by, last_modified_date, version, owner_type, owner_id,
                     amount, description, provider_payment_id, status)
select r.created_by,
       r.created_date,
       r.last_modified_by,
       r.last_modified_date,
       r.version,
       'EVENT_REGISTRATION',
       r.id,
       r.price,
       coalesce(e.name, 'Evenement'),
       r.payment_id,
       if(r.paid, 'PAID', 'OPEN')
from event_registration r
         left join event e on e.id = r.subscribable_id
where r.payment_id is not null;
