package com.example.weatheralert.global.web;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/** 홈 화면 (Thymeleaf). 화면 전용 컨트롤러이며 로직은 두지 않는다. */
@Controller
public class HomeController {

	@GetMapping("/")
	public String home() {
		return "index";
	}
}
