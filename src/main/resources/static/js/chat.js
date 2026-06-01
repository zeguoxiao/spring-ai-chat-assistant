// 全局变量

// 当前对话的唯一标识，用于区分不同对话
let conversationId = null;

// 是否正在等待 AI 回复（防止用户重复点击发送）
let isWaiting = false;

// DOM 元素引用（页面加载后获取，避免重复查询）
const chatContainer = document.getElementById('chatContainer');
const messageInput = document.getElementById('messageInput');
const sendBtn = document.getElementById('sendBtn');
const sendText = document.getElementById('sendText');
const sendLoading = document.getElementById('sendLoading');

// ==================== 核心功能 ====================

/**
 * 发送消息
 * 
 * 执行流程：
 * 1. 获取用户输入的内容
 * 2. 在页面上显示用户消息（气泡）
 * 3. 创建一个空的 AI 消息气泡（等待填充）
 * 4. 调用后端流式接口
 * 5. 逐步把 AI 回复填入气泡（打字机效果）
 */
function sendMessage() {
    const message = messageInput.value.trim();
    
    // 空消息不发送
    if (!message || isWaiting) return;
    
    isWaiting = true;
    updateSendButton(true);
    
    // 在页面上显示用户发送的消息
    appendMessage('user', message);
    
    // 清空输入框
    messageInput.value = '';
    messageInput.style.height = 'auto';
    
    // 创建 AI 回复的占位气泡（带"正在输入..."动画）
    const aiBubble = appendMessage('assistant', '', true);
    const aiContent = aiBubble.querySelector('.message-content');
    
    // 调用后端流式接口
    fetch('/api/chat/stream', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
            message: message,
            conversationId: conversationId
        })
    })
    .then(response => {
        if (!response.ok) {
            throw new Error('网络请求失败: ' + response.status);
        }
        
        // 读取 SSE 数据流
        const reader = response.body.getReader();
        const decoder = new TextDecoder();
        let fullReply = '';
        
        function read() {
            reader.read().then(({ done, value }) => {
                if (done) {
                    // 流结束
                    finishAiReply(aiContent, fullReply);
                    isWaiting = false;
                    updateSendButton(false);
                    return;
                }
                
                // 解析 SSE 数据
                const text = decoder.decode(value);
                const lines = text.split('\n');
                
                for (const line of lines) {
                    if (line.startsWith('data:')) {
                        const data = line.substring(5).trim();
                        
                        if (data === 'DONE') {
                            // AI 说完了
                            finishAiReply(aiContent, fullReply);
                            isWaiting = false;
                            updateSendButton(false);
                            return;
                        } else if (data.startsWith('ERROR:')) {
                            // 出错了
                            aiContent.textContent = '❌ 出错了: ' + data.substring(6);
                            aiContent.style.color = '#ff4d4f';
                            isWaiting = false;
                            updateSendButton(false);
                            return;
                        } else if (data) {
                            // 正常的文本片段，累加到完整回复中
                            fullReply += data;
                            // 实时更新页面上的文字（实现打字机效果）
                            aiContent.textContent = fullReply;
                            // 自动滚动到底部
                            scrollToBottom();
                        }
                    }
                }
                
                read(); // 继续读取下一块数据
            });
        }
        
        read();
    })
    .catch(error => {
        // 网络错误或其他异常
        aiContent.textContent = '❌ 连接失败，请确认后端服务已启动';
        aiContent.style.color = '#ff4d4f';
        console.error('发送消息失败:', error);
        isWaiting = false;
        updateSendButton(false);
    });
}

/**
 * 在页面上添加一条消息
 * 
 * @param {string} role - 角色：'user'（用户）或 'assistant'（AI）
 * @param {string} content - 消息内容
 * @param {boolean} isTyping - 是否显示"正在输入..."动画
 * @returns {HTMLElement} 创建的消息 DOM 元素
 */
function appendMessage(role, content, isTyping = false) {
    const messageDiv = document.createElement('div');
    messageDiv.className = `message ${role}`;
    
    const contentDiv = document.createElement('div');
    contentDiv.className = 'message-content';
    
    if (isTyping) {
        // 显示跳动的三个点动画
        contentDiv.innerHTML = '<div class="typing-indicator"><span></span><span></span><span></span></div>';
    } else {
        contentDiv.textContent = content;
    }
    
    messageDiv.appendChild(contentDiv);
    chatContainer.appendChild(messageDiv);
    
    // 自动滚动到最新消息
    scrollToBottom();
    
    return messageDiv;
}

/**
 * AI 回复完成时的处理
 * 
 * 把"正在输入..."动画替换成实际的回复内容
 * 如果回复内容为空，显示一个提示
 */
function finishAiReply(contentDiv, fullReply) {
    if (fullReply) {
        contentDiv.textContent = fullReply;
    } else {
        contentDiv.textContent = '(AI 没有返回内容，请重试)';
        contentDiv.style.color = '#999';
    }
    scrollToBottom();
}

/**
 * 自动滚动到页面底部
 * 
 * 使用 requestAnimationFrame 确保在 DOM 更新后再滚动
 */
function scrollToBottom() {
    requestAnimationFrame(() => {
        chatContainer.scrollTop = chatContainer.scrollHeight;
    });
}

/**
 * 更新发送按钮状态
 * 
 * @param {boolean} disabled - 是否禁用
 */
function updateSendButton(disabled) {
    sendBtn.disabled = disabled;
    sendText.style.display = disabled ? 'none' : 'inline';
    sendLoading.style.display = disabled ? 'inline' : 'none';
}

/**
 * 开始新对话
 * 
 * 清空页面上的消息，重置对话 ID
 */
function newChat() {
    conversationId = null;
    chatContainer.innerHTML = `
        <div class="message assistant">
            <div class="message-content">
                你好！我是你的智能问答助手 👋<br><br>
                我基于 Spring AI 框架和 Ollama 本地大模型运行。<br>
                你可以问我任何问题，试试看吧！
            </div>
        </div>
    `;
}

// ==================== 输入框交互 ====================

/**
 * 监听输入框的键盘事件
 * 
 * - Enter: 发送消息
 * - Shift + Enter: 换行
 */
messageInput.addEventListener('keydown', function(e) {
    if (e.key === 'Enter' && !e.shiftKey) {
        e.preventDefault(); // 阻止默认的换行行为
        sendMessage();
    }
});

/**
 * 自动调整输入框高度
 * 
 * 当输入内容超过一行时，自动增高输入框
 * 最大高度限制为 120px（约 5 行）
 */
messageInput.addEventListener('input', function() {
    this.style.height = 'auto';
    this.style.height = Math.min(this.scrollHeight, 120) + 'px';
});

// 页面加载完成后，让输入框自动聚焦
messageInput.focus();
