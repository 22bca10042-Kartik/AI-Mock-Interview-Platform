package com.interview.backend.controller;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

/**
 * Legacy plaintext auth endpoints — disabled. Use /auth/register and /auth/login.
 */
@RestController
@RequestMapping("/users")
public class UserController {

    @PostMapping("/register")
    public void registerDisabled() {
        throw new ResponseStatusException(HttpStatus.GONE,
                "This endpoint is retired. Use POST /auth/register");
    }

    @PostMapping("/login")
    public void loginDisabled() {
        throw new ResponseStatusException(HttpStatus.GONE,
                "This endpoint is retired. Use POST /auth/login");
    }
}
