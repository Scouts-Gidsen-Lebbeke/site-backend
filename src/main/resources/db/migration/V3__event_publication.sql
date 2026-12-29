create table event_publication
(
    id                     uuid          not null
        primary key,
    listener_id            varchar(255)  not null,
    event_type             varchar(255)  not null,
    serialized_event       varchar(4000) not null,
    publication_date       datetime(6)   not null,
    completion_date        datetime(6)   null,
    status                 varchar(20)   null,
    completion_attempts    int           not null,
    last_resubmission_date datetime(6)   null
);

create index idx_event_publication_completion_date on event_publication (completion_date);
