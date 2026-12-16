package com.group6.freshfruit.controller;
import com.group6.freshfruit.dto.*;
import com.group6.freshfruit.service.*;
import com.group6.freshfruit.util.ImageStorage;
import jakarta.validation.Valid;
import java.security.Principal;
import java.util.Map;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
@RestController
class RefundController {
    private final RefundService refunds;private final ReturnToStockService returns;
    RefundController(RefundService refunds,ReturnToStockService returns){this.refunds=refunds;this.returns=returns;}
    @GetMapping("/api/quan-tri/van-don/{id}/hang-hoan") Object returnLines(@PathVariable long id){return returns.detail(id);}
    @PostMapping("/api/quan-tri/van-don/{id}/nhan-hoan") Object receive(@PathVariable long id,@Valid @RequestBody ReceiveReturnRequest form,Principal user){returns.receive(id,form,user.getName());return Map.of("ok",true);}
    @GetMapping("/api/quan-tri/hoan-tien") Object list(){return refunds.list();}
    @GetMapping("/api/quan-tri/hoan-tien/du-dieu-kien") Object candidates(){return refunds.eligible();}
    @PostMapping("/api/quan-tri/hoan-tien") Object approve(@Valid @RequestBody ApproveRefundRequest form,Principal user){return Map.of("id",refunds.approve(form,user.getName()));}
    @PostMapping("/api/quan-tri/hoan-tien/{id}/xac-nhan") Object complete(@PathVariable long id,@Valid @RequestBody ConfirmRefundRequest form,Principal user){refunds.complete(id,form,user.getName());return Map.of("ok",true);}
    @PostMapping("/api/quan-tri/hoan-tien/anh") Object upload(@RequestParam("file") MultipartFile file){return Map.of("url",ImageStorage.luu(file));}
    @GetMapping("/api/don-hang/{id}/hoan-tien") Object customer(@PathVariable long id,Principal user){return refunds.forCustomer(id,user.getName());}
}
