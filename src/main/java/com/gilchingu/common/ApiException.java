package com.gilchingu.common;

import org.springframework.http.HttpStatus;

/**
 * 사용자에게 그대로 보여줄 수 있는 메시지를 가진 예외.
 * code 는 프론트에서 화면을 나눌 때 쓴다 (예: OUT_OF_SERVICE_AREA → 지원 지역 밖 화면).
 */
public class ApiException extends RuntimeException {

    private final HttpStatus status;
    private final String code;

    public ApiException(HttpStatus status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    public HttpStatus getStatus() {
        return status;
    }

    public String getCode() {
        return code;
    }
}
