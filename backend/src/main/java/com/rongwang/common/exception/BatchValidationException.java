package com.rongwang.common.exception;

import org.springframework.http.HttpStatus;

import java.util.List;

/**
 * 批量场景的逐项业务校验失败：整个请求被拒绝（如批量导入「全有或全无」），
 * 响应体 data 携带每一项的错误（{@link ItemError}，index 从 1 开始），由 GlobalExceptionHandler 统一处理。
 */
public class BatchValidationException extends RuntimeException {
    private final HttpStatus status;
    private final String code;
    private final String message;
    private final List<ItemError> items;

    public BatchValidationException(HttpStatus status, String code, String message, List<ItemError> items) {
        super(message);
        this.status = status;
        this.code = code;
        this.message = message;
        this.items = items;
    }

    public HttpStatus getStatus() { return status; }
    public String getCode() { return code; }
    @Override public String getMessage() { return message; }
    public List<ItemError> getItems() { return items; }
}
