package api;

import exception.ApiException;
import exception.BadGatewayException;
import exception.FieldIssue;
import exception.ValidationException;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Factory: the one place where the error shape is built.
 *
 * {
 *   "error": {
 *     "code": "VALIDATION_ERROR",
 *     "message": "Validation failed",
 *     "details": [ { "field": "title", "issue": "must not be empty" } ]
 *   }
 * }
 */
public class ErrorResponseFactory {

    private ErrorResponseFactory() {
    }

    /** Known failure (400 / 404 / 422 / 502 / 503). */
    public static ApiResponse from(ApiException e) {
        return new ApiResponse(e.getStatus(), body(e.getCode(), e.getMessage(), issuesOf(e)));
    }

    /** Anything unexpected: 500, INTERNAL_ERROR, same shape. No stack trace or internal text is sent. */
    public static ApiResponse fromUnexpected(Exception e) {
        return new ApiResponse(500, body("INTERNAL_ERROR", "Unexpected error", List.of()));
    }

    private static List<FieldIssue> issuesOf(ApiException e) {
        if (e instanceof ValidationException validation) {
            return validation.getIssues();
        }
        if (e instanceof BadGatewayException badGateway) {
            return badGateway.getIssues();
        }
        return List.of();
    }

    private static Map<String, Object> body(String code, String message, List<FieldIssue> issues) {
        List<Map<String, Object>> details = new ArrayList<>();
        for (FieldIssue issue : issues) {
            Map<String, Object> detail = new LinkedHashMap<>();
            detail.put("field", issue.getField());
            detail.put("issue", issue.getIssue());
            details.add(detail);
        }
        Map<String, Object> error = new LinkedHashMap<>();
        error.put("code", code);
        error.put("message", message);
        error.put("details", details);

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("error", error);
        return body;
    }
}
