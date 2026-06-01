package com.example.chatassistant;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.*;

import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;


@RestController
@RequestMapping("/api/chat")
public class ChatController {

    // Ollama 服务地址，从 application.yml 中读取
    @Value("${ollama.base-url:http://localhost:11434}")
    private String ollamaBaseUrl;

    // 使用的模型名称，从 application.yml 中读取
    @Value("${ollama.model:qwen2.5:1.5b}")
    private String modelName;

    // 对话历史存储：conversationId → 消息列表
    // ConcurrentHashMap 是线程安全的 HashMap
    private final Map<String, List<Map<String, String>>> chatHistory = new ConcurrentHashMap<>();

    // JSON 解析器，用来解析 Ollama 返回的 JSON
    private final ObjectMapper objectMapper = new ObjectMapper();

    // 线程池：流式输出时需要异步处理
    private final ExecutorService executor = Executors.newCachedThreadPool();

    /**
     * 非流式聊天接口
     * 
     * POST /api/chat/send
     * 
     * 流程：
     * 1. 接收用户消息
     * 2. 从历史记录中取出该对话的所有消息
     * 3. 拼接成 Ollama 需要的格式
     * 4. 发送 HTTP 请求给 Ollama
     * 5. 等待完整回复后返回
     */
    @PostMapping("/send")
    public Map<String, String> send(@RequestBody ChatRequest request) {
        String convId = getOrCreateConversationId(request);

        // 把用户消息加入历史记录
        List<Map<String, String>> messages = chatHistory.computeIfAbsent(
                convId, k -> new ArrayList<>());
        messages.add(Map.of("role", "user", "content", request.getMessage()));

        // 调用 Ollama API（非流式）
        String reply = callOllama(false, messages);

        // 把 AI 回复加入历史记录
        messages.add(Map.of("role", "assistant", "content", reply));

        return Map.of(
                "reply", reply,
                "conversationId", convId
        );
    }

    /**
     * 流式聊天接口（打字机效果）
     * 
     * POST /api/chat/stream
     * 
     * 使用 SSE（Server-Sent Events）：
     * - 服务器持续向客户端推送数据片段
     * - 浏览器用 EventSource API 接收
     * - 实现打字机效果
     */
    @PostMapping("/stream")
    public SseEmitter stream(@RequestBody ChatRequest request) {
        // 超时时间 5 分钟
        SseEmitter emitter = new SseEmitter(300_000L);

        String convId = getOrCreateConversationId(request);

        // 把用户消息加入历史记录
        List<Map<String, String>> messages = chatHistory.computeIfAbsent(
                convId, k -> new ArrayList<>());
        messages.add(Map.of("role", "user", "content", request.getMessage()));

        // 在新线程中执行流式调用
        executor.execute(() -> {
            try {
                // 调用 Ollama 的流式 API
                String fullReply = callOllamaStream(messages, chunk -> {
                    try {
                        // 每收到一块内容，通过 SSE 发送给前端
                        emitter.send(chunk);
                    } catch (Exception e) {
                        emitter.completeWithError(e);
                    }
                });

                // 流结束后，把完整回复存入历史记录
                messages.add(Map.of("role", "assistant", "content", fullReply));

                // 发送结束标记
                emitter.send(SseEmitter.event().name("done").data("DONE"));
                emitter.complete();

            } catch (Exception e) {
                try {
                    emitter.send(SseEmitter.event().name("error").data("ERROR:" + e.getMessage()));
                    emitter.completeWithError(e);
                } catch (Exception ex) {
                    emitter.completeWithError(ex);
                }
            }
        });

        return emitter;
    }

    /**
     * 获取对话历史
     * 
     * GET /api/chat/history/{conversationId}
     */
    @GetMapping("/history/{conversationId}")
    public Map<String, Object> history(@PathVariable String conversationId) {
        List<Map<String, String>> messages = chatHistory.getOrDefault(
                conversationId, Collections.emptyList());
        return Map.of(
                "conversationId", conversationId,
                "messages", messages
        );
    }

    // ==================== 核心方法：调用 Ollama API ====================

    /**
     * 调用 Ollama API（非流式）
     * 
     * @param stream 是否流式（false = 等完整回复）
     * @param messages 消息列表
     * @return AI 的回复文本
     */
    private String callOllama(boolean stream, List<Map<String, String>> messages) {
        try {
            // 构建请求体 JSON
            ObjectNode requestBody = objectMapper.createObjectNode();
            requestBody.put("model", modelName);
            requestBody.put("stream", stream);
            ArrayNode messagesArray = requestBody.putArray("messages");
            for (Map<String, String> msg : messages) {
                ObjectNode msgNode = messagesArray.addObject();
                msgNode.put("role", msg.get("role"));
                msgNode.put("content", msg.get("content"));
            }

            // 发送 HTTP POST 请求
            URL url = new URL(ollamaBaseUrl + "/api/chat");
            HttpURLConnection conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("POST");
            conn.setRequestProperty("Content-Type", "application/json");
            conn.setDoOutput(true);
            conn.setConnectTimeout(10000);
            conn.setReadTimeout(300000);

            // 写入请求体
            try (OutputStream os = conn.getOutputStream()) {
                os.write(objectMapper.writeValueAsBytes(requestBody));
            }

            // 读取响应
            int responseCode = conn.getResponseCode();
            if (responseCode != 200) {
                throw new RuntimeException("Ollama 返回错误: HTTP " + responseCode);
            }

            // 读取响应体
            StringBuilder response = new StringBuilder();
            try (BufferedReader br = new BufferedReader(
                    new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = br.readLine()) != null) {
                    response.append(line);
                }
            }

            // 解析 JSON 响应
            JsonNode json = objectMapper.readTree(response.toString());
            return json.path("message").path("content").asText();

        } catch (Exception e) {
            return "❌ 调用 Ollama 失败: " + e.getMessage()
                    + "\n请确认 Ollama 已启动（运行 ollama serve）";
        }
    }


    private String callOllamaStream(List<Map<String, String>> messages,
                                     java.util.function.Consumer<String> onChunk) throws Exception {
        // 构建请求体
        ObjectNode requestBody = objectMapper.createObjectNode();
        requestBody.put("model", modelName);
        requestBody.put("stream", true);  // 流式模式
        ArrayNode messagesArray = requestBody.putArray("messages");
        for (Map<String, String> msg : messages) {
            ObjectNode msgNode = messagesArray.addObject();
            msgNode.put("role", msg.get("role"));
            msgNode.put("content", msg.get("content"));
        }

        // 建立 HTTP 连接
        URL url = new URL(ollamaBaseUrl + "/api/chat");
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        conn.setRequestMethod("POST");
        conn.setRequestProperty("Content-Type", "application/json");
        conn.setDoOutput(true);
        conn.setConnectTimeout(10000);
        conn.setReadTimeout(300000);

        // 写入请求体
        try (OutputStream os = conn.getOutputStream()) {
            os.write(objectMapper.writeValueAsBytes(requestBody));
        }

        int responseCode = conn.getResponseCode();
        if (responseCode != 200) {
            throw new RuntimeException("Ollama 返回错误: HTTP " + responseCode);
        }

        // 逐行读取流式响应
        StringBuilder fullReply = new StringBuilder();
        try (BufferedReader br = new BufferedReader(
                new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = br.readLine()) != null) {
                if (line.isBlank()) continue;

                // 每行都是一个独立的 JSON
                JsonNode json = objectMapper.readTree(line);

                // 检查是否结束
                if (json.path("done").asBoolean(false)) {
                    break;
                }

                // 提取内容片段
                String content = json.path("message").path("content").asText("");
                if (!content.isEmpty()) {
                    fullReply.append(content);
                    // 通过回调把片段发送给前端
                    onChunk.accept(content);
                }
            }
        }

        return fullReply.toString();
    }



    /**
     * 获取或创建对话 ID
     */
    private String getOrCreateConversationId(ChatRequest request) {
        return (request.getConversationId() != null)
                ? request.getConversationId()
                : UUID.randomUUID().toString();
    }

    /**
     * 请求数据模型
     * Spring 自动把前端 JSON 映射成这个类的对象
     */
    public static class ChatRequest {
        private String message;          // 用户输入的消息
        private String conversationId;   // 对话 ID（可选）

        public String getMessage() { return message; }
        public void setMessage(String message) { this.message = message; }
        public String getConversationId() { return conversationId; }
        public void setConversationId(String conversationId) { this.conversationId = conversationId; }
    }
}
