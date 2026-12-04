package com.rongwang.common.exception;

/** 批量校验中单项错误的定位：index 从 1 开始，与请求数组元素一一对应。 */
public record ItemError(int index, String message) {}
