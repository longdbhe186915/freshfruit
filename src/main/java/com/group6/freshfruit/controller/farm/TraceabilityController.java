package com.group6.freshfruit.controller.farm;

import com.group6.freshfruit.service.farm.TraceabilityService;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.server.ResponseStatusException;
import com.group6.freshfruit.service.farm.HarvestService;

@Controller
public class TraceabilityController {
    private final TraceabilityService service;

    private final com.group6.freshfruit.service.farm.HarvestService harvest;

    TraceabilityController(TraceabilityService service, com.group6.freshfruit.service.farm.HarvestService harvest) {
        this.harvest = harvest;
        this.service = service;
    }

    @GetMapping("/farm-owner/lo/{id}/xem-truoc")
    String preview(@PathVariable long id, Model model, HttpServletResponse response) {
        var code = harvest.lot(id).get("qr_code");
        if (code == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        response.setHeader("Cache-Control", "private, no-store");
        model.addAttribute("preview", true);
        model.addAttribute("lot", service.preview(code.toString()).orElse(null));
        return "guest/trace/truy-xuat";
    }

    @GetMapping("/truy-xuat/{code}")
    String page(@PathVariable String code, Model model, HttpServletResponse response, java.security.Principal principal) {
        var trace = service.find(code);
        if (trace.isEmpty()) response.setStatus(404);
        response.setHeader("Cache-Control", "private, no-store");
        if (trace.isPresent() && !trace.get().containsKey("notice") && principal != null) {
            model.addAttribute("deliveries", service.deliveries(code, principal.getName()));
        }
        model.addAttribute("lot", trace.orElse(null));
        return "guest/trace/truy-xuat";
    }

    @GetMapping("/api/truy-xuat/{code}")
    @ResponseBody
    Object data(@PathVariable String code) {
        return Map.of("data", service.find(code).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND)));
    }
}
