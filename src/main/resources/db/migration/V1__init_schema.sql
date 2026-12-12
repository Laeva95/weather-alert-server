-- V1: Phase 6까지의 스키마 (prod/MySQL용)
-- 엔티티에서 Hibernate(MySQLDialect)가 만드는 DDL을 기준으로 작성했다.
-- 이후 엔티티를 바꾸면 이 파일은 고치지 말고 V2__..., V3__... 파일을 새로 추가한다.
-- (Flyway는 이미 실행한 파일의 체크섬을 기억하므로, 실행된 파일을 고치면 서버가 시작되지 않는다)

create table member (
    id bigint not null auto_increment,
    email varchar(100) not null,
    password varchar(100) not null,
    nickname varchar(20) not null,
    role enum ('ADMIN','USER') not null,
    created_at datetime(6) not null,
    email_verified_at datetime(6),
    primary key (id),
    constraint uk_member_email unique (email)
) engine=InnoDB default charset=utf8mb4;

create table region (
    id bigint not null auto_increment,
    sido varchar(20) not null,
    sigungu varchar(20) not null,
    latitude float(53) not null,
    longitude float(53) not null,
    nx integer not null,
    ny integer not null,
    primary key (id),
    constraint uk_region_sido_sigungu unique (sido, sigungu)
) engine=InnoDB default charset=utf8mb4;

create table subscription (
    id bigint not null auto_increment,
    member_id bigint not null,
    region_id bigint not null,
    notify_time time(0) not null,
    rain_probability_threshold integer,
    min_temp_below integer,
    max_temp_above integer,
    channel enum ('EMAIL','LOG','PUSH') not null,
    enabled bit not null,
    last_sent_date date,
    created_at datetime(6) not null,
    primary key (id),
    constraint uk_subscription_member_region_time_channel unique (member_id, region_id, notify_time, channel),
    constraint fk_subscription_member foreign key (member_id) references member (id),
    constraint fk_subscription_region foreign key (region_id) references region (id)
) engine=InnoDB default charset=utf8mb4;

create index idx_subscription_member on subscription (member_id);
create index idx_subscription_enabled_time on subscription (enabled, notify_time);

create table notification_history (
    id bigint not null auto_increment,
    subscription_id bigint not null,
    member_id bigint not null,
    region_name varchar(50) not null,
    forecast_date date,
    sent_at datetime(6) not null,
    channel enum ('EMAIL','LOG','PUSH') not null,
    message varchar(1000) not null,
    success bit not null,
    fail_reason varchar(500),
    test bit not null,
    bundle_size integer,
    primary key (id),
    constraint fk_history_member foreign key (member_id) references member (id)
) engine=InnoDB default charset=utf8mb4;

create index idx_history_member_sent on notification_history (member_id, sent_at);
create index idx_history_sent on notification_history (sent_at);

create table email_verification_token (
    id bigint not null auto_increment,
    member_id bigint not null,
    token_hash varchar(64) not null,
    expires_at datetime(6) not null,
    used_at datetime(6),
    created_at datetime(6) not null,
    primary key (id),
    constraint uk_email_verification_token_hash unique (token_hash),
    constraint fk_email_verification_token_member foreign key (member_id) references member (id)
) engine=InnoDB default charset=utf8mb4;

create table refresh_token (
    id bigint not null auto_increment,
    member_id bigint not null,
    token_hash varchar(64) not null,
    expires_at datetime(6) not null,
    created_at datetime(6) not null,
    primary key (id),
    constraint uk_refresh_token_hash unique (token_hash),
    constraint fk_refresh_token_member foreign key (member_id) references member (id)
) engine=InnoDB default charset=utf8mb4;
