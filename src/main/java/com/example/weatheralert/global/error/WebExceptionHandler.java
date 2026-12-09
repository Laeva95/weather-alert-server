package com.example.weatheralert.global.error;

import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.servlet.ModelAndView;

/**
 * 웹 화면(@Controller)의 BusinessException → 에러 화면(templates/error.html) + 알맞은 HTTP 상태.
 * 예: 다른 사람의 알림 수정 화면 → 404 "알림을 찾을 수 없습니다."
 *
 * <p>@RestController도 @Controller를 포함하므로 이 어드바이스의 대상이 되지만,
 * API용 GlobalExceptionHandler가 우선순위가 더 높아서(@Order) API는 항상 ProblemDetail로 응답한다.
 */
@Slf4j
@Order(Ordered.LOWEST_PRECEDENCE)
@ControllerAdvice(annotations = Controller.class)
public class WebExceptionHandler {

	@ExceptionHandler(BusinessException.class)
	public ModelAndView handleBusiness(BusinessException e, HttpServletResponse response) {
		ErrorCode code = e.getErrorCode();
		log.debug("[웹][{}] {}", code, e.getMessage());
		response.setStatus(code.getStatus().value());
		ModelAndView mav = new ModelAndView("error");
		mav.setStatus(code.getStatus());
		mav.addObject("status", code.getStatus().value());
		mav.addObject("errorMessage", e.getDetail());
		return mav;
	}
}
