package com.group6.freshfruit.controller.farm;

import com.group6.freshfruit.service.farm.FarmExcelService;
import java.io.IOException;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/quan-tri/excel-canh-tac")
class FarmExcelController {
    private final FarmExcelService excel;

    FarmExcelController(FarmExcelService excel) { this.excel=excel; }

    @GetMapping("/{kind}")
    ResponseEntity<byte[]> template(@PathVariable String kind) throws IOException {
        var bytes=excel.template(kind);
        return ResponseEntity.ok().header("Content-Disposition","attachment; filename=mau-"+kind+".xlsx")
                .header("Content-Type","application/vnd.openxmlformats-officedocument.spreadsheetml.sheet").body(bytes);
    }

    @PostMapping("/{kind}")
    Object load(@PathVariable String kind,@RequestParam MultipartFile file,@RequestParam(defaultValue="false") boolean confirm) {
        return Map.of("data",excel.process(kind,file,confirm));
    }
}
