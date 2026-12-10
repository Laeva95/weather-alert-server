package com.example.weatheralert.member.dto;

import com.example.weatheralert.member.entity.Member;
import com.example.weatheralert.member.entity.MemberRole;
import java.time.LocalDateTime;

/** 회원 정보 응답. 비밀번호는 절대 포함하지 않는다. */
public record MemberResponse(Long id, String email, String nickname, MemberRole role, LocalDateTime createdAt,
	boolean emailVerified) {

	public static MemberResponse from(Member member) {
		return new MemberResponse(member.getId(), member.getEmail(), member.getNickname(),
			member.getRole(), member.getCreatedAt(), member.isEmailVerified());
	}
}
