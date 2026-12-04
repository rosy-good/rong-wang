package com.rongwang.ai;

/** 大模型对话客户端（OpenAI 兼容），供 AI 出题服务调用。 */
public interface AiChatClient {

    /**
     * 发起一次对话，返回模型回复文本。
     *
     * @param systemPrompt 系统提示词（规定输出格式）
     * @param userPrompt 用户提示词（出题要求）
     * @return 模型回复的完整文本
     */
    String complete(String systemPrompt, String userPrompt);
}
