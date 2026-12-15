package com.group6.freshfruit.controller;

import com.group6.freshfruit.service.TraceabilityService;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.server.ResponseStatusException;

@Controller
public class TraceabilityController {
    private final TraceabilityService service;

    TraceabilityController(TraceabilityService service) {
        this.service = service;
    }

    @GetMapping("/truy-xuat/{code}")
    String page(@PathVariable String code, Model model, HttpServletResponse response) {
        var trace = service.find(code);
        if (trace.isEmpty()) response.setStatus(404);
        model.addAttribute("lot", trace.orElse(null));
        return "guest/trace/truy-xuat";
    }

    @GetMapping("/api/truy-xuat/{code}")
    @ResponseBody
    Object data(@PathVariable String code) {
        return Map.of("data", service.find(code).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND)));
    }
}
