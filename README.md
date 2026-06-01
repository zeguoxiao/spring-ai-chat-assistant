# 🤖 智能问答助手（Spring Boot + Ollama）

基于 **Spring Boot 3** + **Ollama** 构建的智能问答助手，支持流式输出（打字机效果）和多轮对话。

## 📸 功能特性

- ✅ **多轮对话** - AI 会记住之前聊过的内容
- ✅ **流式输出** - 回复像打字一样逐字显示，体验更好
- ✅ **本地运行** - 使用 Ollama 在本地运行大模型，无需付费 API
- ✅ **简洁 UI** - 干净的聊天界面，移动端也适配

## 🛠️ 技术栈

| 技术 | 版本 | 说明 |
|------|------|------|
| Java | 17+ | 编程语言 |
| Spring Boot | 3.4.5 | Web 框架 |
| Ollama | 0.23+ | 本地大模型运行工具 |
| Thymeleaf | - | 模板引擎 |
| HTML/CSS/JS | - | 前端页面 |

## 🚀 快速开始

### 1. 前置条件

- **JDK 17+** 已安装并配置环境变量
- **Maven 3.8+** 已安装
- **Ollama** 已安装并启动

### 2. 下载 AI 模型

打开终端（或 PowerShell），运行：

```bash
# 下载通义千问 2.5（1.5B 参数，适合学习用，约 1GB）
ollama pull qwen2.5:1.5b
```

> 💡 如果你的电脑配置较好（显存 8G+），可以用更大的模型：
> ```bash
> ollama pull qwen2.5:7b    # 更聪明，但需要约 4.7GB
> ollama pull llama3.1:8b    # Meta 的模型，也不错
> ```

### 3. 启动项目

#### 方式一：命令行（推荐新手）

```bash
# 进入项目目录
cd spring-ai-chat-assistant

# 运行项目（首次运行会下载依赖，需要几分钟）
mvn spring-boot:run
```

#### 方式二：IDEA 打开

1. 打开 IntelliJ IDEA
2. File → Open → 选择 `spring-ai-chat-assistant` 文件夹
3. 等待 Maven 同步完成（右下角进度条走完）
4. 找到 `ChatAssistantApplication.java`
5. 右键 → Run 'ChatAssistantApplication'

### 4. 访问应用

浏览器打开：**http://localhost:8080**

## 📁 项目结构

```
spring-ai-chat-assistant/
├── pom.xml                          # Maven 配置（依赖管理）
├── README.md                        # 项目说明文档
├── .gitignore                       # Git 忽略文件
├── src/main/java/.../
│   ├── ChatAssistantApplication.java  ← 程序入口（启动类）
│   ├── ChatController.java           ← 核心：聊天接口 + 流式输出
│   └── PageController.java          ← 页面路由
└── src/main/resources/
    ├── application.yml              ← 配置文件（Ollama 地址、模型名）
    ├── templates/chat.html         ← 聊天页面
    └── static/
        ├── css/style.css           ← 样式
        └── js/chat.js             ← 前端交互逻辑
```

## ⚙️ 配置说明

在 `application.yml` 中可以修改：

```yaml
ollama:
  base-url: http://localhost:11434  # Ollama 服务地址
  model: qwen2.5:1.5b              # 使用的模型
```

## 🔧 常见问题

### Q: 启动报错 "Connection refused"
确保 Ollama 正在运行。在终端执行：
```bash
ollama serve
```

### Q: 报错 "model not found"
需要先下载模型：
```bash
ollama pull qwen2.5:1.5b
```

### Q: 回复速度很慢
1. 确认使用的是小模型（1.5b），大模型需要更强的硬件
2. 如果有 NVIDIA 显卡，确保安装了 CUDA 驱动

### Q: 想换其他模型
1. 查看已下载的模型：`ollama list`
2. 下载新模型：`ollama pull 模型名`
3. 修改 `application.yml` 中的 `model` 配置

## 📝 学习笔记

这个项目涉及的关键概念：

1. **Spring Boot Web** - 用 Spring 快速搭建 REST API
2. **HTTP 调用** - 通过 HttpURLConnection 调用外部 API（Ollama）
3. **SSE（Server-Sent Events）** - 服务器推送技术，实现流式输出
4. **JSON 解析** - 用 Jackson 解析 Ollama 的响应
5. **对话历史管理** - 用 ConcurrentHashMap 存储多轮对话

## 📄 License

MIT License - 可以自由使用和修改
