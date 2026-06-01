package com.example.chatassistant;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * 页面控制器 - 访问根路径时返回聊天页面
 * 
 * 现在页面放在 static/index.html
 * Spring Boot 自动提供静态文件，这个控制器做重定向
 */
@Controller
public class PageController {

    @GetMapping("/")
    public String chatPage() {
        // 重定向到 static/index.html
        return "redirect:/index.html";
    }
}
