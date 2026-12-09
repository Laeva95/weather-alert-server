package com.example.weatheralert.global.security;

import com.example.weatheralert.member.entity.Member;
import com.example.weatheralert.member.entity.MemberRole;
import java.util.Collection;
import java.util.List;
import lombok.Getter;
import org.springframework.security.core.CredentialsContainer;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

/**
 * 로그인한 회원 정보 (세션에 저장되는 principal).
 * 엔티티(Member)를 세션에 넣지 않고, 화면에 필요한 값만 복사해 둔다.
 * 화면: sec:authentication="principal.nickname", 컨트롤러: @AuthenticationPrincipal MemberUserDetails
 */
@Getter
public class MemberUserDetails implements UserDetails, CredentialsContainer {

	private final Long id;
	private final String email;
	private final String nickname;
	private final MemberRole role;
	private String password;

	public MemberUserDetails(Long id, String email, String password, String nickname, MemberRole role) {
		this.id = id;
		this.email = email;
		this.password = password;
		this.nickname = nickname;
		this.role = role;
	}

	public static MemberUserDetails from(Member member) {
		return new MemberUserDetails(member.getId(), member.getEmail(), member.getPassword(),
			member.getNickname(), member.getRole());
	}

	@Override
	public Collection<? extends GrantedAuthority> getAuthorities() {
		return List.of(new SimpleGrantedAuthority("ROLE_" + role.name()));
	}

	/** 스프링 시큐리티의 "username" = 이 서비스의 이메일 */
	@Override
	public String getUsername() {
		return email;
	}

	@Override
	public String getPassword() {
		return password;
	}

	/** 로그인 성공 후 세션에 비밀번호 해시가 남지 않도록 지운다. */
	@Override
	public void eraseCredentials() {
		this.password = null;
	}
}
