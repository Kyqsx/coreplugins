package br.com.coreplugins.server.web;

import org.springframework.http.HttpStatus;

public class ApiException extends RuntimeException {
   private final HttpStatus status;
   private final String code;

   public ApiException(HttpStatus status, String message) {
      this(status, message, (String)null);
   }

   public ApiException(HttpStatus status, String message, String code) {
      super(message);
      this.status = status;
      this.code = code;
   }

   public String getCode() {
      return this.code;
   }

   public HttpStatus getStatus() {
      return this.status;
   }

   public static ApiException bad(String message) {
      return new ApiException(HttpStatus.BAD_REQUEST, message);
   }

   public static ApiException notFound(String message) {
      return new ApiException(HttpStatus.NOT_FOUND, message);
   }
}
