package com.mall.auth.controller;

import com.mall.auth.dto.LoginRequest;
import com.mall.auth.dto.TokenResponse;
import com.mall.auth.service.AuthService;
import com.mall.common.result.Result;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/login")
    public Result<TokenResponse> login(@Valid @RequestBody LoginRequest request) {
        return Result.ok(authService.login(request));
    }

    @PostMapping("/refresh")
    public Result<TokenResponse> refresh(@RequestBody Map<String, String> body) {
        return Result.ok(authService.refresh(body.get("refreshToken")));
    }

    @PostMapping("/logout")
    public Result<Void> logout(@RequestParam(value = "refreshToken", required = false) String refreshToken) {
        authService.logout(refreshToken);
        return Result.ok();
    }
}
