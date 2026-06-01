package com.example.chatassistant;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;


@SpringBootApplication
public class ChatAssistantApplication {

    public static void main(String[] args) {
        SpringApplication.run(ChatAssistantApplication.class, args);
        System.out.println("=========================================");
        System.out.println("  智能问答助手启动成功！");
        System.out.println("  访问地址: http://localhost:8080");
        System.out.println("=========================================");
    }
}
