package com.tedri.assetmanager.common;

public enum ErrorCode {
    BAD_REQUEST(400, "请求参数错误"),
    UNAUTHORIZED(401, "未登录或登录已过期"),
    FORBIDDEN(403, "没有权限执行该操作"),
    NOT_FOUND(404, "资源不存在"),
    CONFLICT(409, "业务冲突，请检查状态或唯一性"),
    INTERNAL_ERROR(500, "服务内部错误"),
    DATA_SCOPE_DENIED(4031, "超出数据权限范围"),
    MIGRATION_DIRTY(5001, "迁移数据校验失败");

    private final int code;
    private final String message;

    ErrorCode(int code, String message) {
        this.code = code;
        this.message = message;
    }

    public int code() {
        return code;
    }

    public String message() {
        return message;
    }
}
