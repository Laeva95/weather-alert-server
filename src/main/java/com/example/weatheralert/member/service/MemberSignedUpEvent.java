package com.example.weatheralert.member.service;

/** 회원가입 완료 이벤트. 가입 트랜잭션이 커밋된 뒤 인증 메일 발송에 사용한다. */
public record MemberSignedUpEvent(Long memberId) {
}
