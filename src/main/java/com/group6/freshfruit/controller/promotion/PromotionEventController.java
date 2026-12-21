package com.group6.freshfruit.controller.promotion;

import com.group6.freshfruit.dto.promotion.PromotionEventRequest;
import com.group6.freshfruit.service.promotion.PromotionEventService;
import jakarta.validation.Valid;
import java.security.Principal;
import java.util.Map;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/quan-tri/khuyen-mai")
class PromotionEventController {
    private final PromotionEventService events;

    PromotionEventController(PromotionEventService events) {
        this.events = events;
    }

    @GetMapping
    Object list(Principal user) {
        return events.list(user.getName());
    }

    @PostMapping
    Object create(@Valid @RequestBody PromotionEventRequest form, Principal user) {
        return Map.of("id", events.save(user.getName(), null, form));
    }

    @PutMapping("/{id}")
    Object edit(@PathVariable String id, @Valid @RequestBody PromotionEventRequest form, Principal user) {
        return Map.of("id", events.save(user.getName(), id, form));
    }

    @PatchMapping("/{id}/thoi-gian")
    Object reschedule(@PathVariable String id, @Valid @RequestBody PromotionEventRequest.Window form, Principal user) {
        events.reschedule(user.getName(), id, form);
        return Map.of("ok", true);
    }

    @PostMapping("/{id}/ket-thuc")
    Object finish(@PathVariable String id, @Valid @RequestBody PromotionEventRequest.Version form, Principal user) {
        events.finish(user.getName(), id, form.phien_ban());
        return Map.of("ok", true);
    }

    @DeleteMapping("/{id}")
    Object remove(@PathVariable String id, @RequestParam String phien_ban, Principal user) {
        events.remove(user.getName(), id, phien_ban);
        return Map.of("ok", true);
    }
}
