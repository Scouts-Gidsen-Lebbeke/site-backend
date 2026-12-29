alter table membership add column confirmation_token varchar(36) null;
update membership set confirmation_token = uuid();
alter table membership modify confirmation_token varchar(36) not null;
alter table membership add constraint uk_membership_confirmation_token unique (confirmation_token);

alter table activity_registration add column confirmation_token varchar(36) null;
update activity_registration set confirmation_token = uuid();
alter table activity_registration modify confirmation_token varchar(36) not null;
alter table activity_registration add constraint uk_activity_registration_confirmation_token unique (confirmation_token);

alter table event_registration add column confirmation_token varchar(36) null;
update event_registration set confirmation_token = uuid();
alter table event_registration modify confirmation_token varchar(36) not null;
alter table event_registration add constraint uk_event_registration_confirmation_token unique (confirmation_token);
