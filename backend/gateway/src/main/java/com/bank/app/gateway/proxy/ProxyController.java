package com.bank.app.gateway.proxy;

import java.net.URI;

import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestTemplate;
import jakarta.servlet.http.HttpServletRequest;

@RestController
@RequestMapping("/api")
public class ProxyController {

  private final RestTemplate restTemplate;

  public ProxyController(RestTemplate restTemplate) {
    this.restTemplate = restTemplate;
  }

  @GetMapping("/**")
  public ResponseEntity<?> get(HttpServletRequest request) {
    return proxy(request, null);
  }

  @PostMapping("/**")
  public ResponseEntity<?> post(HttpServletRequest request, @RequestBody(required = false) String body) {
    return proxy(request, body);
  }

  @PutMapping("/**")
  public ResponseEntity<?> put(HttpServletRequest request, @RequestBody(required = false) String body) {
    return proxy(request, body);
  }

  @PatchMapping("/**")
  public ResponseEntity<?> patch(HttpServletRequest request, @RequestBody(required = false) String body) {
    return proxy(request, body);
  }

  @DeleteMapping("/**")
  public ResponseEntity<?> delete(HttpServletRequest request) {
    return proxy(request, null);
  }

  private ResponseEntity<?> proxy(HttpServletRequest request, String body) {
    var path = request.getRequestURI();
    var stripped = path.replaceFirst("/api", "");
    var query = request.getQueryString();

    var target = resolveTarget(stripped);
    if (target == null) {
      return ResponseEntity.notFound().build();
    }

    var url = target + stripped + (query != null ? "?" + query : "");

    var headers = new HttpHeaders();
    var headerNames = request.getHeaderNames();
    while (headerNames.hasMoreElements()) {
      var name = headerNames.nextElement();
      if (name.equalsIgnoreCase("host") || name.equalsIgnoreCase("content-length")) {
        continue;
      }
      headers.add(name, request.getHeader(name));
    }

    var method = HttpMethod.valueOf(request.getMethod());
    var entity = body != null ? new HttpEntity<>(body, headers) : new HttpEntity<>(headers);
    try {
      return restTemplate.exchange(URI.create(url), method, entity, String.class);
    } catch (Exception e) {
      return ResponseEntity.status(502).body("Proxy error: " + e.getMessage());
    }
  }

  private String resolveTarget(String path) {
    if (path.startsWith("/auth")) {
      return null;
    }
    if (path.startsWith("/accounts")) {
      return "http://account-service:8081";
    }
    if (path.startsWith("/transfers")) {
      return "http://transaction-service:8082";
    }
    if (path.startsWith("/notifications")) {
      return "http://notification-service:8083";
    }
    return null;
  }
}
