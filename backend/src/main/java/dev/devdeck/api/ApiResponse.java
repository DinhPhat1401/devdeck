package dev.devdeck.api;

import java.util.List;

public record ApiResponse<T>(boolean success, String message, T data, List<String> errors, int httpStatus) {
    public static <T> ApiResponse<T> ok(String message, T data) {
        return new ApiResponse<>(true, message, data, List.of(), 200);
    }

    public static ApiResponse<Void> failure(int status, String message, List<String> errors) {
        return new ApiResponse<>(false, message, null, List.copyOf(errors), status);
    }
}
