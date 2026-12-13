-- V3: 푸시를 받을 기기 (Phase 8, FCM)
-- collate utf8mb4_bin: Firebase Installation ID는 대소문자를 구분하는 값이다.
-- MySQL 기본 정렬(_ai_ci)은 'abc'와 'ABC'를 같은 값으로 봐서, 서로 다른 기기가 중복으로 처리될 수 있다.
create table device (
    id bigint not null auto_increment,
    member_id bigint not null,
    installation_id varchar(200) not null,
    platform enum ('ANDROID','WEB') not null,
    updated_at datetime(6) not null,
    primary key (id),
    constraint uk_device_installation_id unique (installation_id),
    constraint fk_device_member foreign key (member_id) references member (id)
) engine=InnoDB default charset=utf8mb4 collate=utf8mb4_bin;

create index idx_device_member on device (member_id);
