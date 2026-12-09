package com.example.weatheralert.member.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.weatheralert.global.error.BusinessException;
import com.example.weatheralert.global.error.ErrorCode;
import com.example.weatheralert.member.entity.Member;
import com.example.weatheralert.member.entity.MemberRole;
import com.example.weatheralert.member.repository.MemberRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

/** 회원가입 서비스 테스트. 실제 DB(테스트용 인메모리 H2)와 BCrypt를 사용하고, 테스트마다 롤백한다. */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class MemberServiceTest {

	@Autowired
	private MemberService memberService;

	@Autowired
	private MemberRepository memberRepository;

	@Autowired
	private PasswordEncoder passwordEncoder;

	@Test
	@DisplayName("가입하면 비밀번호는 BCrypt로 저장되고 역할은 USER")
	void 회원가입() {
		Long id = memberService.signup("user@example.com", "password123", "날씨요정");

		Member member = memberRepository.findById(id).orElseThrow();
		assertThat(member.getEmail()).isEqualTo("user@example.com");
		assertThat(member.getNickname()).isEqualTo("날씨요정");
		assertThat(member.getRole()).isEqualTo(MemberRole.USER);
		assertThat(member.getCreatedAt()).isNotNull();
		assertThat(member.getPassword())
			.isNotEqualTo("password123")       // 원문 저장 금지
			.startsWith("$2");                 // BCrypt 해시 형식 ($2a$10$...)
		assertThat(passwordEncoder.matches("password123", member.getPassword())).isTrue();
	}

	@Test
	@DisplayName("같은 비밀번호라도 해시는 매번 다르다 (salt)")
	void 해시_salt() {
		Long id1 = memberService.signup("a@example.com", "samePassword1", "회원A");
		Long id2 = memberService.signup("b@example.com", "samePassword1", "회원B");

		assertThat(memberRepository.findById(id1).orElseThrow().getPassword())
			.isNotEqualTo(memberRepository.findById(id2).orElseThrow().getPassword());
	}

	@Test
	@DisplayName("이메일은 앞뒤 공백 제거 + 소문자로 저장, 닉네임은 앞뒤 공백 제거")
	void 이메일_정규화() {
		Long id = memberService.signup("  User@Example.COM ", "password123", " 닉네임 ");

		Member member = memberRepository.findById(id).orElseThrow();
		assertThat(member.getEmail()).isEqualTo("user@example.com");
		assertThat(member.getNickname()).isEqualTo("닉네임");
	}

	@Test
	@DisplayName("이미 가입된 이메일이면 DUPLICATE_EMAIL (대소문자만 달라도 중복)")
	void 이메일_중복() {
		memberService.signup("dup@example.com", "password123", "첫번째");

		assertThatThrownBy(() -> memberService.signup("DUP@example.com", "password456", "두번째"))
			.isInstanceOfSatisfying(BusinessException.class,
				e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.DUPLICATE_EMAIL));
		assertThat(memberRepository.count()).isEqualTo(1);
	}

	@Test
	@DisplayName("내 정보 조회: 비밀번호 없이 반환, 없는 회원은 MEMBER_NOT_FOUND")
	void 내정보_조회() {
		Long id = memberService.signup("me@example.com", "password123", "나");

		assertThat(memberService.getMember(id).email()).isEqualTo("me@example.com");
		assertThatThrownBy(() -> memberService.getMember(-1L))
			.isInstanceOfSatisfying(BusinessException.class,
				e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.MEMBER_NOT_FOUND));
	}
}
