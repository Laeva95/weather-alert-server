package com.example.weatheralert.member.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.unauthenticated;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import com.example.weatheralert.global.security.MemberUserDetails;
import com.example.weatheralert.member.entity.MemberRole;
import com.example.weatheralert.member.repository.MemberRepository;
import com.example.weatheralert.member.service.MemberService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/** 회원가입/로그인/로그아웃 화면과 보안 설정(접근 제어, CSRF, API 체인) 테스트 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class MemberWebControllerTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private MemberService memberService;

	@Autowired
	private MemberRepository memberRepository;

	private static MemberUserDetails loginUser() {
		return new MemberUserDetails(1L, "user@example.com", "unused", "날씨요정", MemberRole.USER);
	}

	@Nested
	@DisplayName("접근 제어")
	class AccessControl {

		@Test
		@DisplayName("로그인이 필요한 페이지에 비로그인으로 접근하면 로그인 화면으로 리다이렉트")
		void 비로그인_리다이렉트() throws Exception {
			mockMvc.perform(get("/members/me"))
				.andExpect(status().is3xxRedirection())
				.andExpect(redirectedUrl("/login")); // Spring Security 7은 상대 경로로 리다이렉트
		}

		@Test
		@DisplayName("공개 페이지와 공개 API는 로그인 없이 접근 가능")
		void 공개_경로() throws Exception {
			for (String path : new String[] {"/", "/login", "/signup", "/forecast", "/api/v1/regions"}) {
				mockMvc.perform(get(path)).andExpect(status().isOk());
			}
		}

		@Test
		@DisplayName("공개되지 않은 API는 로그인 화면 리다이렉트가 아니라 401 (앱용 체인)")
		void API는_401() throws Exception {
			mockMvc.perform(get("/api/v1/subscriptions"))
				.andExpect(status().isUnauthorized());
		}

		@Test
		@DisplayName("API 체인은 세션 쿠키를 만들지 않는다 (stateless)")
		void API_stateless() throws Exception {
			var result = mockMvc.perform(get("/api/v1/regions")).andReturn();
			assertThat(result.getRequest().getSession(false)).isNull();
		}

		@Test
		@DisplayName("test 프로파일(local 아님)에서는 H2 콘솔 경로가 공개되지 않는다")
		void H2콘솔_local_전용() throws Exception {
			mockMvc.perform(get("/h2-console"))
				.andExpect(status().is3xxRedirection())
				.andExpect(redirectedUrl("/login")); // Spring Security 7은 상대 경로로 리다이렉트
		}
	}

	@Nested
	@DisplayName("회원가입")
	class Signup {

		@Test
		@DisplayName("성공하면 로그인 화면으로 리다이렉트 (PRG)")
		void 성공() throws Exception {
			mockMvc.perform(post("/signup").with(csrf())
					.param("email", "new@example.com")
					.param("nickname", "새회원")
					.param("password", "password123")
					.param("passwordConfirm", "password123"))
				.andExpect(status().is3xxRedirection())
				.andExpect(redirectedUrl("/login?signup"));

			assertThat(memberRepository.findByEmail("new@example.com")).isPresent();
		}

		@Test
		@DisplayName("CSRF 토큰 없이 POST하면 403")
		void CSRF_없음() throws Exception {
			mockMvc.perform(post("/signup")
					.param("email", "new@example.com")
					.param("nickname", "새회원")
					.param("password", "password123")
					.param("passwordConfirm", "password123"))
				.andExpect(status().isForbidden());

			assertThat(memberRepository.findByEmail("new@example.com")).isEmpty();
		}

		@Test
		@DisplayName("가입 화면의 폼에는 CSRF 토큰이 숨은 필드로 들어간다")
		void CSRF_토큰_렌더링() throws Exception {
			mockMvc.perform(get("/signup"))
				.andExpect(content().string(containsString("name=\"_csrf\"")));
			mockMvc.perform(get("/login"))
				.andExpect(content().string(containsString("name=\"_csrf\"")));
		}

		@Test
		@DisplayName("입력 검증 실패 시 같은 화면에 필드별 오류 메시지 (비밀번호는 다시 채우지 않음)")
		void 입력_검증() throws Exception {
			mockMvc.perform(post("/signup").with(csrf())
					.param("email", "not-an-email")
					.param("nickname", "a")
					.param("password", "short1")
					.param("passwordConfirm", "different"))
				.andExpect(status().isOk())
				.andExpect(view().name("member/signup"))
				.andExpect(model().attributeHasFieldErrors("signupForm", "email", "nickname", "password"))
				.andExpect(content().string(containsString("이메일 형식이 올바르지 않습니다.")))
				.andExpect(content().string(containsString("비밀번호는 8~64자로 입력해 주세요.")))
				.andExpect(content().string(not(containsString("value=\"short1\""))));
		}

		@Test
		@DisplayName("비밀번호 확인이 다르면 오류")
		void 비밀번호_확인_불일치() throws Exception {
			mockMvc.perform(post("/signup").with(csrf())
					.param("email", "new@example.com")
					.param("nickname", "새회원")
					.param("password", "password123")
					.param("passwordConfirm", "password124"))
				.andExpect(status().isOk())
				.andExpect(model().attributeHasFieldErrors("signupForm", "passwordConfirmed"))
				.andExpect(content().string(containsString("비밀번호가 일치하지 않습니다.")));
		}

		@Test
		@DisplayName("이미 가입된 이메일이면 이메일 칸에 오류 표시")
		void 이메일_중복() throws Exception {
			memberService.signup("dup@example.com", "password123", "기존회원");

			mockMvc.perform(post("/signup").with(csrf())
					.param("email", "dup@example.com")
					.param("nickname", "새회원")
					.param("password", "password123")
					.param("passwordConfirm", "password123"))
				.andExpect(status().isOk())
				.andExpect(model().attributeHasFieldErrorCode("signupForm", "email", "DUPLICATE_EMAIL"))
				.andExpect(content().string(containsString("이미 가입된 이메일입니다.")));
		}
	}

	@Nested
	@DisplayName("로그인 / 로그아웃")
	class LoginLogout {

		@Test
		@DisplayName("올바른 이메일/비밀번호로 로그인 성공 (이메일 대소문자 무시)")
		void 로그인_성공() throws Exception {
			memberService.signup("login@example.com", "password123", "로그인회원");

			mockMvc.perform(formLogin("/login").userParameter("email")
					.user("Login@Example.com").password("password123"))
				.andExpect(status().is3xxRedirection())
				.andExpect(redirectedUrl("/"))
				.andExpect(authenticated().withUsername("login@example.com"));
		}

		@Test
		@DisplayName("비밀번호가 틀리면 /login?error, 인증되지 않음")
		void 로그인_실패() throws Exception {
			memberService.signup("login@example.com", "password123", "로그인회원");

			mockMvc.perform(formLogin("/login").userParameter("email")
					.user("login@example.com").password("wrong-password"))
				.andExpect(redirectedUrl("/login?error"))
				.andExpect(unauthenticated());
		}

		@Test
		@DisplayName("로그아웃하면 /login?logout 으로 이동하고 인증이 풀린다")
		void 로그아웃() throws Exception {
			mockMvc.perform(post("/logout").with(csrf()).with(user(loginUser())))
				.andExpect(redirectedUrl("/login?logout"))
				.andExpect(unauthenticated());
		}

		@Test
		@DisplayName("헤더: 로그인 후에는 닉네임과 로그아웃 버튼, 로그인 전에는 로그인/회원가입")
		void 헤더_로그인_상태() throws Exception {
			mockMvc.perform(get("/").with(user(loginUser())))
				.andExpect(content().string(containsString("날씨요정")))
				.andExpect(content().string(containsString("로그아웃</button>")))
				.andExpect(content().string(not(containsString("회원가입하고 알림 받기"))));

			mockMvc.perform(get("/"))
				.andExpect(content().string(containsString("회원가입")))
				.andExpect(content().string(not(containsString("로그아웃</button>"))));
		}

		@Test
		@DisplayName("이미 로그인했으면 로그인/회원가입 화면 대신 홈으로")
		void 로그인_상태에서_로그인화면() throws Exception {
			mockMvc.perform(get("/login").with(user(loginUser())))
				.andExpect(redirectedUrl("/"));
			mockMvc.perform(get("/signup").with(user(loginUser())))
				.andExpect(redirectedUrl("/"));
		}

		@Test
		@DisplayName("로그인 후 내 정보 페이지에서 가입 정보 확인")
		void 내정보() throws Exception {
			Long id = memberService.signup("me@example.com", "password123", "나야나");
			MemberUserDetails me = new MemberUserDetails(id, "me@example.com", "unused", "나야나", MemberRole.USER);

			mockMvc.perform(get("/members/me").with(user(me)))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString("me@example.com")));
		}
	}
}
