package com.example.weatheralert.global.security;

import com.example.weatheralert.member.repository.MemberRepository;
import com.example.weatheralert.member.service.MemberService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 폼 로그인 시 스프링 시큐리티가 호출: 이메일로 회원을 찾아 MemberUserDetails로 돌려준다.
 * 비밀번호 비교는 스프링 시큐리티(DaoAuthenticationProvider)가 PasswordEncoder로 한다.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MemberUserDetailsService implements UserDetailsService {

	private final MemberRepository memberRepository;

	@Override
	public UserDetails loadUserByUsername(String email) throws UsernameNotFoundException {
		return memberRepository.findByEmail(MemberService.normalizeEmail(email))
			.map(MemberUserDetails::from)
			// 메시지는 화면에 노출하지 않는다 (가입 여부를 알려주지 않기 위해 실패 메시지는 하나로 통일)
			.orElseThrow(() -> new UsernameNotFoundException("회원 없음"));
	}
}
