package br.com.coreplugins.server.web;

import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class ApiExceptionHandler {
   @ExceptionHandler({IllegalArgumentException.class})
   public ResponseEntity badRequest(IllegalArgumentException e) {
      return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(Map.of("error", e.getMessage()));
   }

   @ExceptionHandler({ApiException.class})
   public ResponseEntity api(ApiException e) {
      Map<String, String> body = e.getCode() == null ? Map.of("error", e.getMessage()) : Map.of("error", e.getMessage(), "code", e.getCode());
      return ResponseEntity.status(e.getStatus()).body(body);
   }

   @ExceptionHandler({MethodArgumentNotValidException.class})
   public ResponseEntity invalid(MethodArgumentNotValidException e) {
      String msg = (String)e.getBindingResult().getFieldErrors().stream().map((f) -> {
         String var10000 = f.getField();
         return var10000 + ": " + f.getDefaultMessage();
      }).findFirst().orElse("requisição inválida");
      return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(Map.of("error", msg));
   }
}
