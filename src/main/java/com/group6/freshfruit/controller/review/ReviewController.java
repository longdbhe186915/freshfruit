package com.group6.freshfruit.controller.review;

import com.group6.freshfruit.dto.review.CreateReviewRequest;
import com.group6.freshfruit.dto.inventory.ReasonRequest;
import com.group6.freshfruit.service.review.ReviewService;
import jakarta.validation.Valid;
import java.security.Principal;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** API đánh giá sản phẩm: xem công khai, khách gửi đánh giá, chủ shop ẩn/hiện lại. */
@RestController
public class ReviewController {

    private final ReviewService service;

    public ReviewController(ReviewService service) {
        this.service = service;
    }

    @GetMapping("/api/san-pham/{id}/danh-gia")
    public Map<String, Object> publicReviews(
            @PathVariable long id,
            @RequestParam(defaultValue = "1") int trang) {
        return service.publicReviews(id, trang);
    }

    @PostMapping("/api/danh-gia")
    public ResponseEntity<Map<String, Object>> submit(
            @Valid @RequestBody CreateReviewRequest req,
            Principal principal) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(service.submitReview(principal.getName(), req));
    }

    @GetMapping("/api/quan-tri/danh-gia")
    public Map<String, Object> adminList(
            @RequestParam(defaultValue = "1") int trang,
            @RequestParam(defaultValue = "10") int kichThuoc,
            @RequestParam(required = false) String trangThai) {
        return service.adminReviews(trang, kichThuoc, trangThai);
    }

    @PostMapping("/api/quan-tri/danh-gia/{id}/an")
    public Map<String, Object> hide(
            @PathVariable long id,
            @RequestBody(required = false) ReasonRequest req,
            Principal principal) {
        return service.hideReview(id, req, principal.getName());
    }

    @PostMapping("/api/quan-tri/danh-gia/{id}/hien")
    public Map<String, Object> unhide(@PathVariable long id, Principal principal) {
        return service.unhideReview(id, principal.getName());
    }
}
