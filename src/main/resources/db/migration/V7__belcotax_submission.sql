create table belcotax_submission
(
    id                 int auto_increment
        primary key,
    created_by         varchar(255) null,
    created_date       datetime(6)  null,
    last_modified_by   varchar(255) null,
    last_modified_date datetime(6)  null,
    version            int          not null,
    income_year        int          not null,
    environment        varchar(20)  not null,
    enterprise_number  varchar(10)  not null,
    fiche_count        int          not null,
    status             varchar(20)  not null,
    failure            varchar(20)  null,
    bulk_id            varchar(255) null,
    problems           longtext     null
);
